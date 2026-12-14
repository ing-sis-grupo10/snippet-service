package ar.edu.austral.grupo10.snippet.service;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.TestRunResult;
import ar.edu.austral.grupo10.snippet.dto.TestCaseRequest;
import ar.edu.austral.grupo10.snippet.dto.TestCaseResponse;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.model.TestCase;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import ar.edu.austral.grupo10.snippet.repository.TestCaseRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

// #8: ver los tests requiere acceso al snippet; crearlos, editarlos o borrarlos, ser el owner.
// Igual que en SnippetService, no se llama a otro servicio con la transacción abierta.
@Service
public class TestCaseService {

    private final SnippetAccess access;
    private final SnippetRepository snippets;
    private final TestCaseRepository testCases;
    private final TransactionTemplate transaction;
    private final AssetClient assets;
    private final Languages languages;

    public TestCaseService(
            SnippetAccess access,
            SnippetRepository snippets,
            TestCaseRepository testCases,
            TransactionTemplate transaction,
            AssetClient assets,
            Languages languages) {
        this.access = access;
        this.snippets = snippets;
        this.testCases = testCases;
        this.transaction = transaction;
        this.assets = assets;
        this.languages = languages;
    }

    public List<TestCaseResponse> list(String userId, UUID snippetId) {
        access.requireRole(userId, snippetId);
        return testCases.findBySnippetIdOrderByName(snippetId).stream()
                .map(TestCaseResponse::from)
                .toList();
    }

    public TestCaseResponse create(String userId, UUID snippetId, TestCaseRequest request) {
        access.requireOwner(userId, snippetId);
        Snippet snippet = findSnippet(snippetId);
        TestCase testCase =
                new TestCase(snippet, request.name(), request.inputs(), request.expectedOutputs());
        return TestCaseResponse.from(testCases.save(testCase));
    }

    public TestCaseResponse update(
            String userId, UUID snippetId, UUID testId, TestCaseRequest request) {
        access.requireOwner(userId, snippetId);
        return transaction.execute(
                status -> {
                    TestCase testCase = find(snippetId, testId);
                    testCase.update(request.name(), request.inputs(), request.expectedOutputs());
                    return TestCaseResponse.from(testCase);
                });
    }

    public void delete(String userId, UUID snippetId, UUID testId) {
        access.requireOwner(userId, snippetId);
        testCases.delete(find(snippetId, testId));
    }

    // #9: correr un test alcanza con tener acceso al snippet.
    public TestRunResult run(String userId, UUID snippetId, UUID testId) {
        access.requireRole(userId, snippetId);
        // El test se lee antes que el snippet: si justo lo editan, la revisión que queda es la
        // vieja y
        // el resultado no se guarda.
        TestCase testCase = find(snippetId, testId);
        Snippet snippet = findSnippet(snippetId);
        TestRunResult result =
                languages
                        .get(snippet.getLanguage())
                        .runTest(
                                assets.get(snippet.getContentId()),
                                snippet.getVersion(),
                                testCase.getInputs(),
                                testCase.getExpectedOutputs());
        // Mientras corría pueden haberlo borrado, o haber editado el test o el código. En ese caso
        // este
        // resultado ya no vale: se devuelve a quien lo pidió, pero no se guarda.
        transaction.executeWithoutResult(
                status ->
                        testCases
                                .findForUpdate(testId)
                                .filter(t -> t.getRunRevision() == testCase.getRunRevision())
                                .ifPresent(
                                        t ->
                                                t.recordRun(
                                                        result.passed(),
                                                        result.outputs(),
                                                        result.error())));
        return result;
    }

    private Snippet findSnippet(UUID id) {
        return snippets.findById(id).orElseThrow(() -> new SnippetNotFoundException(id));
    }

    // Se busca también por snippet: así no se puede tocar el test de otro usando un snippet propio.
    private TestCase find(UUID snippetId, UUID testId) {
        return testCases
                .findByIdAndSnippetId(testId, snippetId)
                .orElseThrow(() -> new TestCaseNotFoundException(testId));
    }
}
