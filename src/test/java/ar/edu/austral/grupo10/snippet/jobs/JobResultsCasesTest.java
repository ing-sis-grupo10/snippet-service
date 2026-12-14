package ar.edu.austral.grupo10.snippet.jobs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.Role;
import ar.edu.austral.grupo10.snippet.dto.SnippetDetail;
import ar.edu.austral.grupo10.snippet.dto.TestCaseResponse;
import ar.edu.austral.grupo10.snippet.model.LintViolation;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.model.TestCase;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import ar.edu.austral.grupo10.snippet.repository.TestCaseRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

// Cada carpeta de cases/job-results es un caso: input.json tiene el resultado que llega del
// lenguaje
// y expected.json cómo queda el snippet. En todos hay un snippet que ya se había linteado y
// formateado y tiene un test, y está esperando los resultados nuevos de las tres cosas.
@SpringBootTest(properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
class JobResultsCasesTest {

    private static final Path CASES = Path.of("src/test/resources/cases/job-results");

    @Autowired private List<BackgroundOperation<?>> operations;
    @Autowired private SnippetRepository snippets;
    @Autowired private TestCaseRepository testCases;
    @Autowired private TransactionTemplate transaction;
    @Autowired private JsonMapper json;
    @MockitoBean private AssetClient assets;

    private final Map<UUID, String> files = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        testCases.deleteAll();
        snippets.deleteAll();
        doAnswer(i -> files.put(i.getArgument(0), i.getArgument(1)))
                .when(assets)
                .put(any(), anyString());
        doAnswer(i -> files.remove(i.<UUID>getArgument(0))).when(assets).delete(any());
    }

    static List<String> cases() throws IOException {
        try (Stream<Path> folders = Files.list(CASES)) {
            return folders.map(folder -> folder.toFile().getName()).sorted().toList();
        }
    }

    @ParameterizedTest
    @MethodSource("cases")
    void theSnippetEndsUpAsExpected(String name) throws Exception {
        JsonNode input = json.readTree(Files.readString(CASES.resolve(name).resolve("input.json")));
        ObjectNode expected =
                (ObjectNode)
                        json.readTree(
                                Files.readString(CASES.resolve(name).resolve("expected.json")));
        Snippet snippet = waitingSnippet();
        UUID testId = waitingTest(snippet);
        int current = 2;
        ObjectNode result = (ObjectNode) input.get("result");
        result.put("snippetId", snippet.getId().toString());
        result.put("testId", testId.toString());
        result.put(
                "revision", input.get("revision").asString().equals("old") ? current - 1 : current);

        // Un mismo resultado puede llegar dos veces: tiene que dar lo mismo.
        complete(operation(input.get("operation").asString()), result);
        complete(operation(input.get("operation").asString()), result);

        JsonNode wantedFiles = expected.remove("files");
        if (wantedFiles != null) {
            assertThat(new TreeSet<>(files.values()))
                    .containsExactlyElementsOf(
                            wantedFiles.valueStream().map(JsonNode::asString).toList());
        }
        JsonNode wantedTest = expected.remove("test");
        if (wantedTest != null) {
            TestCase saved = testCases.findById(testId).orElseThrow();
            JSONAssert.assertEquals(
                    wantedTest.toString(),
                    json.writeValueAsString(TestCaseResponse.from(saved)),
                    JSONCompareMode.STRICT_ORDER);
        }
        Snippet saved = snippets.findById(snippet.getId()).orElseThrow();
        JSONAssert.assertEquals(
                expected.toString(),
                json.writeValueAsString(SnippetDetail.from(saved, "Ana", "codigo", Role.OWNER)),
                JSONCompareMode.STRICT_ORDER);
    }

    private Snippet waitingSnippet() {
        UUID content = UUID.randomUUID();
        UUID formatted = UUID.randomUUID();
        files.put(content, "codigo");
        files.put(formatted, "viejo formateado");
        Snippet snippet =
                new Snippet(
                        UUID.randomUUID(), content, "auth0|ana", "Hola", "", "printscript", "1.1");
        snippet.startLint();
        snippet.finishLint(List.of(new LintViolation("vieja", "De antes", 1, 1)));
        snippet.startFormat();
        snippet.finishFormat(formatted);
        snippet.startLint();
        snippet.startFormat();
        return snippets.save(snippet);
    }

    // Crearlo es la revisión 1; editar el snippet, la 2.
    private UUID waitingTest(Snippet snippet) {
        TestCase testCase =
                testCases.save(new TestCase(snippet, "Saluda", List.of(), List.of("Hola")));
        transaction.executeWithoutResult(status -> testCases.startRuns(snippet.getId()));
        return testCase.getId();
    }

    private BackgroundOperation<?> operation(String name) {
        return operations.stream().filter(o -> o.name().equals(name)).findFirst().orElseThrow();
    }

    private <R extends JobResult> void complete(BackgroundOperation<R> operation, JsonNode result) {
        operation.complete(json.treeToValue(result, operation.resultType()));
    }
}
