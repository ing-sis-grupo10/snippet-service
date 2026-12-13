package ar.edu.austral.grupo10.snippet.service;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.TestRunResult;
import ar.edu.austral.grupo10.snippet.dto.TestCaseRequest;
import ar.edu.austral.grupo10.snippet.dto.TestCaseResponse;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.model.TestCase;
import ar.edu.austral.grupo10.snippet.repository.TestCaseRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// #8: ver los tests requiere acceso al snippet; crearlos, editarlos o borrarlos, ser el owner.
@Service
public class TestCaseService {

    private final SnippetService snippets;
    private final TestCaseRepository testCases;
    private final AssetClient assets;
    private final Languages languages;

    public TestCaseService(
            SnippetService snippets,
            TestCaseRepository testCases,
            AssetClient assets,
            Languages languages) {
        this.snippets = snippets;
        this.testCases = testCases;
        this.assets = assets;
        this.languages = languages;
    }

    @Transactional(readOnly = true)
    public List<TestCaseResponse> list(String userId, UUID snippetId) {
        snippets.findAccessible(userId, snippetId);
        return testCases.findBySnippetIdOrderByName(snippetId).stream()
                .map(TestCaseResponse::from)
                .toList();
    }

    @Transactional
    public TestCaseResponse create(String userId, UUID snippetId, TestCaseRequest request) {
        Snippet snippet = findOwned(userId, snippetId);
        requireName(request);
        TestCase testCase =
                new TestCase(
                        snippet,
                        request.name(),
                        copy(request.inputs()),
                        copy(request.expectedOutputs()));
        return TestCaseResponse.from(testCases.save(testCase));
    }

    @Transactional
    public TestCaseResponse update(
            String userId, UUID snippetId, UUID testId, TestCaseRequest request) {
        findOwned(userId, snippetId);
        requireName(request);
        TestCase testCase = find(snippetId, testId);
        testCase.update(request.name(), copy(request.inputs()), copy(request.expectedOutputs()));
        return TestCaseResponse.from(testCase);
    }

    @Transactional
    public void delete(String userId, UUID snippetId, UUID testId) {
        findOwned(userId, snippetId);
        testCases.delete(find(snippetId, testId));
    }

    // #9: correr un test alcanza con tener acceso al snippet.
    @Transactional
    public TestRunResult run(String userId, UUID snippetId, UUID testId) {
        Snippet snippet = snippets.findAccessible(userId, snippetId);
        TestCase testCase = find(snippetId, testId);
        TestRunResult result =
                languages
                        .get(snippet.getLanguage())
                        .runTest(
                                assets.get(snippetId),
                                snippet.getVersion(),
                                testCase.getInputs(),
                                testCase.getExpectedOutputs());
        testCase.recordRun(result.passed(), result.outputs(), result.error());
        return result;
    }

    private Snippet findOwned(String userId, UUID snippetId) {
        Snippet snippet = snippets.findAccessible(userId, snippetId);
        snippets.requireOwner(userId, snippetId);
        return snippet;
    }

    // Se busca también por snippet: así no se puede tocar el test de otro usando un snippet propio.
    private TestCase find(UUID snippetId, UUID testId) {
        return testCases
                .findByIdAndSnippetId(testId, snippetId)
                .orElseThrow(() -> new TestCaseNotFoundException(testId));
    }

    private static void requireName(TestCaseRequest request) {
        if (request.name() == null || request.name().isBlank()) {
            throw new IllegalArgumentException("Falta el campo name");
        }
    }

    private static List<String> copy(List<String> values) {
        return values == null ? new ArrayList<>() : new ArrayList<>(values);
    }
}
