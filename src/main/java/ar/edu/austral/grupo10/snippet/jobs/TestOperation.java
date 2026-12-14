package ar.edu.austral.grupo10.snippet.jobs;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.model.PendingJob;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.model.TestCase;
import ar.edu.austral.grupo10.snippet.repository.TestCaseRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

// #16. Acá cada trabajo es un test, no un snippet: si uno falla o tarda, los otros siguen.
@Component
class TestOperation implements BackgroundOperation<TestResult> {

    private final TestCaseRepository testCases;
    private final TransactionTemplate transaction;
    private final AssetClient assets;

    TestOperation(
            TestCaseRepository testCases, TransactionTemplate transaction, AssetClient assets) {
        this.testCases = testCases;
        this.transaction = transaction;
        this.assets = assets;
    }

    @Override
    public String name() {
        return "test";
    }

    @Override
    public List<PendingJob> pending(Instant sentBefore) {
        return testCases.findRunsToSend(sentBefore);
    }

    @Override
    public Optional<Object> request(PendingJob job) {
        return testCases
                .findWithSnippet(job.id())
                .filter(testCase -> testCase.isRunPending(job.revision()))
                .map(testCase -> request(testCase, job.revision()));
    }

    private TestRequest request(TestCase testCase, int revision) {
        Snippet snippet = testCase.getSnippet();
        return new TestRequest(
                snippet.getId(),
                testCase.getId(),
                revision,
                assets.get(snippet.getContentId()),
                snippet.getVersion(),
                testCase.getInputs(),
                testCase.getExpectedOutputs());
    }

    @Override
    public void markSent(PendingJob job) {
        testCases.markRunSent(job.id(), job.revision(), Instant.now());
    }

    @Override
    public Class<TestResult> resultType() {
        return TestResult.class;
    }

    @Override
    public void complete(TestResult result) {
        record(result.id(), result.revision(), result.passed(), result.outputs(), result.error());
    }

    @Override
    public void fail(UUID id, int revision) {
        record(id, revision, false, List.of(), "No se pudo correr el test");
    }

    private void record(UUID id, int revision, boolean passed, List<String> outputs, String error) {
        transaction.executeWithoutResult(
                status ->
                        testCases
                                .findForUpdate(id)
                                .filter(testCase -> testCase.isRunPending(revision))
                                .ifPresent(t -> t.recordRun(passed, outputs, error)));
    }
}
