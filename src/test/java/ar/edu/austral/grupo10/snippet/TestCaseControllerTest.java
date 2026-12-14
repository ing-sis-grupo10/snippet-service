package ar.edu.austral.grupo10.snippet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.LanguageClient;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.Role;
import ar.edu.austral.grupo10.snippet.client.TestRunResult;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import ar.edu.austral.grupo10.snippet.repository.TestCaseRepository;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

// Lo que se verifica mirando la base, porque la API no lo devuelve. El resto de los tests de
// casos de prueba está en TestCaseControllerCasesTest.
@SpringBootTest(properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
@AutoConfigureMockMvc
class TestCaseControllerTest {

    private static final String ANA = "auth0|ana";
    private static final UUID CONTENT_ID = UUID.randomUUID();
    private static final String BODY =
            "{\"name\":\"Saluda\",\"inputs\":[\"Juan\"],\"expectedOutputs\":[\"Hola Juan\"]}";

    @Autowired private MockMvc mvc;
    @Autowired private SnippetRepository snippets;
    @Autowired private TestCaseRepository testCases;

    @MockitoBean private AssetClient assets;
    @MockitoBean private PermissionClient permissions;
    @MockitoBean private Languages languages;

    private final LanguageClient printScript = mock(LanguageClient.class);

    private UUID snippetId;

    @BeforeEach
    void setUp() {
        when(languages.get("printscript")).thenReturn(printScript);
        Snippet snippet =
                new Snippet(UUID.randomUUID(), CONTENT_ID, ANA, "Hola", "", "printscript", "1.1");
        snippetId = snippets.save(snippet).getId();
        when(permissions.roleOf(ANA, snippetId)).thenReturn(Optional.of(Role.OWNER));
    }

    // Primero los tests: apuntan a un snippet.
    @AfterEach
    void cleanUp() {
        testCases.deleteAll();
        snippets.deleteAll();
    }

    private static RequestPostProcessor ana() {
        return jwt().jwt(j -> j.subject(ANA))
                .authorities(
                        new SimpleGrantedAuthority("SCOPE_read:snippets"),
                        new SimpleGrantedAuthority("SCOPE_write:snippets"));
    }

    private String createTest() throws Exception {
        String response =
                mvc.perform(
                                post("/snippets/" + snippetId + "/tests")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(BODY)
                                        .with(ana()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    @Test
    void deletingTheSnippetDeletesItsTests() throws Exception {
        createTest();
        mvc.perform(delete("/snippets/" + snippetId).with(ana())).andExpect(status().isNoContent());
        assertThat(testCases.count()).isZero();
    }

    @Test
    void runSavesOutputsErrorAndDate() throws Exception {
        String testId = createTest();
        when(assets.get(CONTENT_ID)).thenReturn("println(\"Hola Juan\");");
        when(printScript.runTest(
                        "println(\"Hola Juan\");", "1.1", List.of("Juan"), List.of("Hola Juan")))
                .thenReturn(new TestRunResult(false, List.of("Chau"), "Faltan inputs"));

        mvc.perform(post("/snippets/" + snippetId + "/tests/" + testId + "/run").with(ana()))
                .andExpect(status().isOk());

        var saved = testCases.findAll().get(0);
        assertThat(saved.getLastOutputs()).containsExactly("Chau");
        assertThat(saved.getLastError()).isEqualTo("Faltan inputs");
        assertThat(saved.getLastRunAt()).isNotNull();
    }
}
