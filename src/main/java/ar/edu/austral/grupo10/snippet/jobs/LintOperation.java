package ar.edu.austral.grupo10.snippet.jobs;

import ar.edu.austral.grupo10.snippet.model.LintViolation;
import ar.edu.austral.grupo10.snippet.model.PendingJob;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

// #15
@Component
class LintOperation implements BackgroundOperation<LintResult> {

    private final SnippetRepository snippets;
    private final TransactionTemplate transaction;
    private final RulesRequestFactory requests;

    LintOperation(
            SnippetRepository snippets,
            TransactionTemplate transaction,
            RulesRequestFactory requests) {
        this.snippets = snippets;
        this.transaction = transaction;
        this.requests = requests;
    }

    @Override
    public String name() {
        return "lint";
    }

    @Override
    public List<PendingJob> pending(Instant sentBefore) {
        return snippets.findLintToSend(sentBefore);
    }

    @Override
    public Optional<Object> request(PendingJob job) {
        return snippets.findById(job.id())
                .filter(snippet -> snippet.isLintPending(job.revision()))
                .map(snippet -> requests.create(snippet, job.revision(), RuleKind.LINT));
    }

    @Override
    public void markSent(PendingJob job) {
        snippets.markLintSent(job.id(), job.revision(), Instant.now());
    }

    @Override
    public Class<LintResult> resultType() {
        return LintResult.class;
    }

    @Override
    public void complete(LintResult result) {
        if (result.status() == LintResult.Status.FAILED) {
            fail(result.id(), result.revision());
            return;
        }
        List<LintViolation> violations =
                result.violations().stream()
                        .map(d -> new LintViolation(d.rule(), d.message(), d.line(), d.column()))
                        .toList();
        ifPending(result.id(), result.revision(), snippet -> snippet.finishLint(violations));
    }

    @Override
    public void fail(UUID id, int revision) {
        ifPending(id, revision, Snippet::failLint);
    }

    private void ifPending(UUID id, int revision, Consumer<Snippet> change) {
        transaction.executeWithoutResult(
                status ->
                        snippets.findForUpdate(id)
                                .filter(snippet -> snippet.isLintPending(revision))
                                .ifPresent(change));
    }
}
