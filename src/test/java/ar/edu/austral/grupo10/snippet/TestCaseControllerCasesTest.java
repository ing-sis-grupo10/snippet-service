package ar.edu.austral.grupo10.snippet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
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
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

// Cada carpeta de cases/test-cases es un caso: input.json tiene una secuencia de pedidos y
// expected.json una respuesta por cada uno. En todos hay un snippet de Ana compartido con Beto.
@SpringBootTest(properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
@AutoConfigureMockMvc
class TestCaseControllerCasesTest {

    private static final Path CASES = Path.of("src/test/resources/cases/test-cases");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID CONTENT_ID = UUID.randomUUID();
    private static final String CODE = "println(\"Hola Juan\");";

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
        when(assets.get(CONTENT_ID)).thenReturn(CODE);
        Snippet snippet =
                new Snippet(
                        UUID.randomUUID(),
                        CONTENT_ID,
                        "auth0|ana",
                        "Hola",
                        "",
                        "printscript",
                        "1.1");
        snippetId = snippets.save(snippet).getId();
        when(permissions.roleOf("auth0|ana", snippetId)).thenReturn(Optional.of(Role.OWNER));
        when(permissions.roleOf("auth0|beto", snippetId)).thenReturn(Optional.of(Role.READ));
    }

    // Primero los tests: apuntan a un snippet.
    @AfterEach
    void cleanUp() {
        testCases.deleteAll();
        snippets.deleteAll();
    }

    static List<String> cases() throws IOException {
        try (Stream<Path> folders = Files.list(CASES)) {
            return folders.map(folder -> CASES.relativize(folder).toString()).sorted().toList();
        }
    }

    @ParameterizedTest
    @MethodSource("cases")
    void requestsGetTheExpectedResponses(String name) throws Exception {
        JsonNode input = read(name, "input.json");
        JsonNode expected = read(name, "expected.json");
        JsonNode requests = input.get("requests");
        assertThat(requests.size()).isEqualTo(expected.size());

        if (input.has("runResult")) {
            TestRunResult result = JSON.treeToValue(input.get("runResult"), TestRunResult.class);
            when(printScript.runTest(CODE, "1.1", List.of("Juan"), List.of("Hola Juan")))
                    .thenReturn(result);
        }

        String testId = "";
        for (int i = 0; i < requests.size(); i++) {
            JsonNode step = requests.get(i);
            JsonNode wanted = expected.get(i);
            String path =
                    step.get("path")
                            .asString()
                            .replace("{snippetId}", snippetId.toString())
                            .replace("{testId}", testId);

            String response =
                    mvc.perform(toRequest(step, path))
                            .andExpect(status().is(wanted.get("status").asInt()))
                            .andReturn()
                            .getResponse()
                            .getContentAsString(StandardCharsets.UTF_8);

            if (wanted.has("body")) {
                // La respuesta puede traer campos de más, como el id, que cambia en cada corrida.
                JSONAssert.assertEquals(
                        wanted.get("body").toString(), response, JSONCompareMode.STRICT_ORDER);
            }
            if (wanted.get("status").asInt() == 201) {
                testId = JSON.readTree(response).get("id").asString();
            }
        }
    }

    private static JsonNode read(String name, String file) throws IOException {
        return JSON.readTree(Files.readString(CASES.resolve(name).resolve(file)));
    }

    private static MockHttpServletRequestBuilder toRequest(JsonNode step, String path) {
        String user = "auth0|" + step.get("user").asString();
        MockHttpServletRequestBuilder builder =
                request(HttpMethod.valueOf(step.get("method").asString()), path)
                        .with(
                                jwt().jwt(j -> j.subject(user))
                                        .authorities(
                                                new SimpleGrantedAuthority("SCOPE_read:snippets"),
                                                new SimpleGrantedAuthority(
                                                        "SCOPE_write:snippets")));
        if (step.has("body")) {
            builder.contentType(MediaType.APPLICATION_JSON).content(step.get("body").toString());
        }
        return builder;
    }
}
