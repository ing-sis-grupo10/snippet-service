package ar.edu.austral.grupo10.snippet.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.Diagnostic;
import ar.edu.austral.grupo10.snippet.client.LanguageClient;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.Relation;
import ar.edu.austral.grupo10.snippet.model.LintViolation;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

// Formato de errores, ordenamiento, paginado y CORS. Los pedidos inválidos están en
// InvalidRequestsCasesTest
@SpringBootTest(
        properties = {
            "AUTH0_DOMAIN=test.example.com",
            "AUTH0_AUDIENCE=https://test-api",
            "CORS_ALLOWED_ORIGINS=http://localhost:5173,https://otra-ui.test"
        })
@AutoConfigureMockMvc
class InvalidRequestsTest {

    private static final String ANA = "auth0|ana";

    @Autowired private MockMvc mvc;
    @Autowired private SnippetRepository repository;

    @MockitoBean private AssetClient assets;
    @MockitoBean private PermissionClient permissions;
    @MockitoBean private Languages languages;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
    }

    private static RequestPostProcessor ana() {
        return jwt().jwt(j -> j.subject(ANA))
                .authorities(
                        new SimpleGrantedAuthority("SCOPE_read:snippets"),
                        new SimpleGrantedAuthority("SCOPE_write:snippets"));
    }

    private ResultActions send(String path, String body) throws Exception {
        return mvc.perform(
                post(path).with(ana()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String snippet(String name, String description, String content) {
        return "{\"name\":\"%s\",\"description\":\"%s\",\"language\":\"printscript\",\"version\":\"1.1\",\"content\":\"%s\"}"
                .formatted(name, description, content);
    }

    @Test
    void unknownPathAndMethodHaveTheCommonFormat() throws Exception {
        mvc.perform(get("/no-existe").with(ana()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").exists());
        mvc.perform(post("/languages").with(ana()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void ourOwnErrorsDoNotLeakDetails() throws Exception {
        when(languages.available()).thenThrow(new IllegalArgumentException("detalle interno"));
        mvc.perform(get("/languages").with(ana()))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Error interno"));
    }

    private UUID save(String name, String language, boolean valid) {
        UUID id = UUID.randomUUID();
        Snippet snippet = new Snippet(id, UUID.randomUUID(), ANA, name, "", language, "1");
        snippet.finishLint(
                valid ? List.of() : List.of(new LintViolation("regla", "mensaje", 1, 1)));
        repository.save(snippet);
        return id;
    }

    @ParameterizedTest
    @CsvSource({
        "'name,asc',     a b c",
        "'name,desc',    c b a",
        "'language,asc', b a c",
        "'valid,asc',    b a c",
        "'valid,desc',   a c b"
    })
    void sortsByEveryFieldOfTheContract(String sort, String expected) throws Exception {
        List<UUID> ids =
                List.of(save("a", "l2", true), save("b", "l1", false), save("c", "l3", true));
        when(permissions.snippetIds(ANA, Relation.ALL)).thenReturn(ids);

        ResultActions result =
                mvc.perform(get("/snippets").param("sort", sort).param("sort", "name").with(ana()))
                        .andExpect(status().isOk());
        String[] names = expected.split(" ");
        for (int i = 0; i < names.length; i++) {
            result.andExpect(jsonPath("$.content[" + i + "].name", is(names[i])));
        }
    }

    // Con nombres iguales, cada snippet tiene que aparecer en una sola página.
    @Test
    void pagesDoNotRepeatSnippetsWithTheSameName() throws Exception {
        List<UUID> ids = List.of(save("x", "l", true), save("x", "l", true), save("x", "l", true));
        when(permissions.snippetIds(ANA, Relation.ALL)).thenReturn(ids);

        List<String> sorted = ids.stream().map(UUID::toString).sorted().toList();
        for (int page = 0; page < 3; page++) {
            mvc.perform(
                            get("/snippets")
                                    .param("size", "1")
                                    .param("page", String.valueOf(page))
                                    .with(ana()))
                    .andExpect(jsonPath("$.content[0].id").value(sorted.get(page)));
        }
    }

    @Test
    void longViolationMessageCanBeSaved() throws Exception {
        LanguageClient language = mock(LanguageClient.class);
        when(languages.get("printscript")).thenReturn(language);
        when(language.language()).thenReturn("printscript");
        when(language.lint(anyString(), anyString(), any()))
                .thenReturn(List.of(new Diagnostic("regla", "m".repeat(2000), 1, 1)));

        send("/snippets", snippet("a", "", "x")).andExpect(status().isCreated());
        assertThat(repository.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5173", "https://otra-ui.test"})
    void configuredOriginsAreAllowed(String origin) throws Exception {
        mvc.perform(preflight(origin))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin));
    }

    @Test
    void otherOriginsAreRejected() throws Exception {
        mvc.perform(preflight("https://maliciosa.test")).andExpect(status().isForbidden());
    }

    private static RequestBuilder preflight(String origin) {
        return options("/snippets")
                .header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST");
    }
}
