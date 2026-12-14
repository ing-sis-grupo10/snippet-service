package ar.edu.austral.grupo10.snippet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.Diagnostic;
import ar.edu.austral.grupo10.snippet.client.InvalidCodeException;
import ar.edu.austral.grupo10.snippet.client.LanguageClient;
import ar.edu.austral.grupo10.snippet.client.LanguageInfo;
import ar.edu.austral.grupo10.snippet.client.LanguageRequestException;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.Relation;
import ar.edu.austral.grupo10.snippet.client.Role;
import ar.edu.austral.grupo10.snippet.client.RuleDefinition;
import ar.edu.austral.grupo10.snippet.client.ServiceUnavailableException;
import ar.edu.austral.grupo10.snippet.dto.UserResponse;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import ar.edu.austral.grupo10.snippet.repository.UserRulesRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

// Cada carpeta de cases/snippets y cases/rules es un caso: input.json tiene los pedidos (y cómo se
// comporta el lenguaje) y expected.json las respuestas: "body" si es un JSON, "text" si es un
// archivo. En todos hay un snippet de Ana compartido con Beto.
@SpringBootTest(properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
@AutoConfigureMockMvc
class SnippetControllerCasesTest {

    private static final Path CASES = Path.of("src/test/resources/cases");
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final RuleDefinition NAMING =
            new RuleDefinition(
                    "naming", "Nombres", "enum", List.of("camel", "snake"), true, "camel");
    private static final RuleDefinition READ_INPUT =
            new RuleDefinition("read_input", "readInput", "flag", List.of(), true, null);
    private static final RuleDefinition INDENT =
            new RuleDefinition("indent", "Indentación", "number", List.of(), true, 2);

    @Autowired private MockMvc mvc;
    @Autowired private SnippetRepository repository;
    @Autowired private UserRulesRepository userRules;

    @MockitoBean private AssetClient assets;
    @MockitoBean private PermissionClient permissions;
    @MockitoBean private Languages languages;

    private final LanguageClient printScript = mock(LanguageClient.class);

    private UUID snippetId;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        userRules.deleteAll();
        Snippet snippet =
                new Snippet(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "auth0|ana",
                        "Hola",
                        "",
                        "printscript",
                        "1.1");
        snippet.finishLint(List.of());
        snippetId = repository.save(snippet).getId();

        when(assets.get(snippet.getContentId())).thenReturn("println(1);");
        when(permissions.roleOf("auth0|ana", snippetId)).thenReturn(Optional.of(Role.OWNER));
        when(permissions.roleOf("auth0|beto", snippetId)).thenReturn(Optional.of(Role.READ));
        when(permissions.snippetIds("auth0|ana", Relation.OWNED)).thenReturn(List.of(snippetId));
        when(permissions.searchUsers("snippet"))
                .thenReturn(
                        List.of(
                                new UserResponse("auth0|ana", "Ana", "ana@snippet.test"),
                                new UserResponse("auth0|beto", "Beto", "beto@snippet.test")));

        when(permissions.usersById(Set.of("auth0|ana")))
                .thenReturn(List.of(new UserResponse("auth0|ana", "Ana", "ana@snippet.test")));

        when(languages.get("printscript")).thenReturn(printScript);
        when(languages.get("python"))
                .thenThrow(new LanguageRequestException("Lenguaje no soportado: python"));
        when(languages.available())
                .thenReturn(
                        List.of(
                                new LanguageInfo(
                                        "printscript", List.of("1.0", "1.1"), "1.1", "ps")));
        when(printScript.language()).thenReturn("printscript");
        when(printScript.info())
                .thenReturn(new LanguageInfo("printscript", List.of("1.0", "1.1"), "1.1", "ps"));
        when(printScript.rules(RuleKind.LINT, "1.1")).thenReturn(List.of(NAMING, READ_INPUT));
        when(printScript.rules(RuleKind.FORMAT, "1.1")).thenReturn(List.of(INDENT));
    }

    static List<String> cases() throws IOException {
        List<String> cases = new ArrayList<>();
        for (String group : List.of("rules", "snippets")) {
            try (Stream<Path> folders = Files.list(CASES.resolve(group))) {
                folders.map(folder -> group + "/" + folder.toFile().getName())
                        .sorted()
                        .forEach(cases::add);
            }
        }
        return cases;
    }

    @ParameterizedTest
    @MethodSource("cases")
    void requestsGetTheExpectedResponses(String name) throws Exception {
        JsonNode input = read(name, "input.json");
        JsonNode expected = read(name, "expected.json");
        JsonNode requests = input.get("requests");
        assertThat(requests.size()).isEqualTo(expected.size());
        configureLanguage(input);

        for (int i = 0; i < requests.size(); i++) {
            JsonNode step = requests.get(i);
            JsonNode wanted = expected.get(i);
            int wantedStatus = wanted.get("status").asInt();
            String path = step.get("path").asString().replace("{snippetId}", snippetId.toString());

            MockHttpServletResponse result =
                    mvc.perform(toRequest(step, path))
                            .andExpect(status().is(wantedStatus))
                            .andReturn()
                            .getResponse();
            String response = result.getContentAsString(StandardCharsets.UTF_8);

            if (wanted.has("body")) {
                // La respuesta puede traer campos de más, como fechas e ids.
                JSONAssert.assertEquals(
                        wanted.get("body").toString(), response, JSONCompareMode.STRICT_ORDER);
            }
            if (wanted.has("text")) {
                assertThat(response).isEqualTo(wanted.get("text").asString());
                for (var header : wanted.get("headers").properties()) {
                    assertThat(result.getHeader(header.getKey()))
                            .isEqualTo(header.getValue().asString());
                }
            }
            if (wantedStatus >= 400) {
                assertNothingWasSaved();
            }
        }
    }

    private void configureLanguage(JsonNode input) {
        if (input.has("lint")) {
            when(printScript.lint(anyString(), anyString(), any()))
                    .thenReturn(diagnostics(input.get("lint")));
        }
        if (input.has("validateErrors")) {
            doThrow(new InvalidCodeException(diagnostics(input.get("validateErrors"))))
                    .when(printScript)
                    .validate(anyString(), anyString());
        }
        if (input.has("formatted")) {
            when(printScript.format("println(1);", "1.1", List.of()))
                    .thenReturn(input.get("formatted").asString());
        }
        if (input.has("rulesError")) {
            doThrow(new LanguageRequestException(input.get("rulesError").asString()))
                    .when(printScript)
                    .checkRules(any(), anyString(), any());
        }
        if (input.has("usersDown")) {
            when(permissions.usersById(any()))
                    .thenThrow(
                            new ServiceUnavailableException(
                                    "permisos", new IllegalStateException()));
        }
        if (input.has("languageDown")) {
            var down = new ServiceUnavailableException("printscript", new IllegalStateException());
            doThrow(down).when(printScript).validate(anyString(), anyString());
            doThrow(down).when(printScript).info();
            when(printScript.format(anyString(), anyString(), any())).thenThrow(down);
        }
    }

    private void assertNothingWasSaved() {
        assertThat(repository.count()).isEqualTo(1);
        assertThat(userRules.count()).isZero();
        verify(assets, never()).put(any(), anyString());
        verify(permissions, never()).grant(any(), any(), any());
    }

    private static List<Diagnostic> diagnostics(JsonNode nodes) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        for (JsonNode node : nodes) {
            diagnostics.add(JSON.treeToValue(node, Diagnostic.class));
        }
        return diagnostics;
    }

    private static JsonNode read(String name, String file) throws IOException {
        return JSON.readTree(Files.readString(CASES.resolve(name).resolve(file)));
    }

    // Sin "user" va sin token. Sin "scopes" lleva los dos permisos.
    private static MockHttpServletRequestBuilder toRequest(JsonNode step, String path) {
        MockHttpServletRequestBuilder builder =
                request(HttpMethod.valueOf(step.get("method").asString()), path);
        if (step.has("user")) {
            String user = "auth0|" + step.get("user").asString();
            List<SimpleGrantedAuthority> authorities = new ArrayList<>();
            if (step.has("scopes")) {
                for (JsonNode scope : step.get("scopes")) {
                    authorities.add(new SimpleGrantedAuthority("SCOPE_" + scope.asString()));
                }
            } else {
                authorities.add(new SimpleGrantedAuthority("SCOPE_read:snippets"));
                authorities.add(new SimpleGrantedAuthority("SCOPE_write:snippets"));
            }
            builder.with(
                    jwt().jwt(j -> j.subject(user))
                            .authorities(authorities.toArray(SimpleGrantedAuthority[]::new)));
        }
        if (step.has("body")) {
            builder.contentType(MediaType.APPLICATION_JSON).content(step.get("body").toString());
        }
        return builder;
    }
}
