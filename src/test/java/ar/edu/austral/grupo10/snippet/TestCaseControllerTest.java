package ar.edu.austral.grupo10.snippet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
@AutoConfigureMockMvc
class TestCaseControllerTest {

    private static final String ANA = "auth0|ana";
    private static final String BETO = "auth0|beto";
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
        when(permissions.roleOf(BETO, snippetId)).thenReturn(Optional.of(Role.READ));
    }

    // Primero los tests: apuntan a un snippet.
    @AfterEach
    void cleanUp() {
        testCases.deleteAll();
        snippets.deleteAll();
    }

    private static RequestPostProcessor user(String sub) {
        return jwt().jwt(j -> j.subject(sub))
                .authorities(
                        new SimpleGrantedAuthority("SCOPE_read:snippets"),
                        new SimpleGrantedAuthority("SCOPE_write:snippets"));
    }

    private static MockHttpServletRequestBuilder json(
            MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private String url() {
        return "/snippets/" + snippetId + "/tests";
    }

    private String createTest() throws Exception {
        String response =
                mvc.perform(json(post(url()), BODY).with(user(ANA)))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    @Test
    void ownerCreatesAndReaderSeesTheTest() throws Exception {
        createTest();
        mvc.perform(get(url()).with(user(BETO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Saluda"))
                .andExpect(jsonPath("$[0].inputs[0]").value("Juan"))
                .andExpect(jsonPath("$[0].expectedOutputs[0]").value("Hola Juan"))
                .andExpect(jsonPath("$[0].lastStatus").value("NOT_RUN"));
    }

    @Test
    void readerCannotCreate() throws Exception {
        mvc.perform(json(post(url()), BODY).with(user(BETO))).andExpect(status().isForbidden());
        assertThat(testCases.count()).isZero();
    }

    @Test
    void nameIsRequired() throws Exception {
        mvc.perform(json(post(url()), "{}").with(user(ANA))).andExpect(status().isBadRequest());
    }

    @Test
    void ownerUpdatesAndDeletes() throws Exception {
        String testId = createTest();
        mvc.perform(json(put(url() + "/" + testId), "{\"name\":\"Otro\"}").with(user(ANA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Otro"))
                .andExpect(jsonPath("$.inputs").isEmpty());
        mvc.perform(delete(url() + "/" + testId).with(user(ANA))).andExpect(status().isNoContent());
        assertThat(testCases.count()).isZero();
    }

    @Test
    void unknownTestIsNotFound() throws Exception {
        mvc.perform(delete(url() + "/" + UUID.randomUUID()).with(user(ANA)))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingTheSnippetDeletesItsTests() throws Exception {
        createTest();
        mvc.perform(delete("/snippets/" + snippetId).with(user(ANA)))
                .andExpect(status().isNoContent());
        assertThat(testCases.count()).isZero();
    }

    private String runTest(TestRunResult result) throws Exception {
        String testId = createTest();
        when(assets.get(CONTENT_ID)).thenReturn("println(\"Hola Juan\");");
        when(printScript.runTest(
                        "println(\"Hola Juan\");", "1.1", List.of("Juan"), List.of("Hola Juan")))
                .thenReturn(result);
        String runUrl = url() + "/" + testId + "/run";
        mvc.perform(post(runUrl).with(user(BETO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passed").value(result.passed()));
        return testId;
    }

    @Test
    void readerRunsATestAndTheResultIsSaved() throws Exception {
        runTest(new TestRunResult(true, List.of("Hola Juan"), null));
        var saved = testCases.findAll().get(0);
        assertThat(saved.getLastStatus().name()).isEqualTo("PASSED");
        assertThat(saved.getLastOutputs()).containsExactly("Hola Juan");
        assertThat(saved.getLastRunAt()).isNotNull();
    }

    @Test
    void wrongOutputIsFailedAndExecutionProblemIsError() throws Exception {
        runTest(new TestRunResult(false, List.of("Chau"), null));
        assertThat(testCases.findAll().get(0).getLastStatus().name()).isEqualTo("FAILED");
        testCases.deleteAll();

        runTest(new TestRunResult(false, List.of(), "Faltan inputs"));
        assertThat(testCases.findAll().get(0).getLastError()).isEqualTo("Faltan inputs");
        assertThat(testCases.findAll().get(0).getLastStatus().name()).isEqualTo("ERROR");
    }
}
