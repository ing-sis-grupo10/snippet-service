package ar.edu.austral.grupo10.snippet.jobs;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.ServiceUnavailableException;
import ar.edu.austral.grupo10.snippet.model.PendingJob;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

// #12. El código formateado va en un archivo aparte: el que escribió el usuario nunca se toca.
@Component
class FormatOperation implements BackgroundOperation<FormatResult> {

    private static final Logger LOG = LoggerFactory.getLogger(FormatOperation.class);

    private final SnippetRepository snippets;
    private final TransactionTemplate transaction;
    private final RulesRequestFactory requests;
    private final AssetClient assets;

    FormatOperation(
            SnippetRepository snippets,
            TransactionTemplate transaction,
            RulesRequestFactory requests,
            AssetClient assets) {
        this.snippets = snippets;
        this.transaction = transaction;
        this.requests = requests;
        this.assets = assets;
    }

    @Override
    public String name() {
        return "format";
    }

    @Override
    public List<PendingJob> pending(Instant sentBefore) {
        return snippets.findFormatToSend(sentBefore);
    }

    @Override
    public Optional<Object> request(PendingJob job) {
        return findPending(job.id(), job.revision())
                .map(snippet -> requests.create(snippet, job.revision(), RuleKind.FORMAT));
    }

    @Override
    public void markSent(PendingJob job) {
        snippets.markFormatSent(job.id(), job.revision(), Instant.now());
    }

    @Override
    public Class<FormatResult> resultType() {
        return FormatResult.class;
    }

    // Igual que al editar: primero el archivo nuevo, después se confirma en la base y al final se
    // borra el que ya no se usa.
    @Override
    public void complete(FormatResult result) {
        if (result.status() == FormatResult.Status.FAILED) {
            fail(result.id(), result.revision());
            return;
        }
        if (findPending(result.id(), result.revision()).isEmpty()) {
            return;
        }
        UUID formatted = UUID.randomUUID();
        assets.put(formatted, result.content());
        UUID unused = transaction.execute(status -> replaceFile(result, formatted));
        if (unused != null) {
            tryToDelete(unused);
        }
    }

    // Devuelve el archivo que dejó de hacer falta: el anterior (si había) o, si mientras tanto
    // cambió el snippet, el que se acaba de subir.
    private UUID replaceFile(FormatResult result, UUID formatted) {
        Snippet snippet = snippets.findForUpdate(result.id()).orElse(null);
        if (snippet == null || !snippet.isFormatPending(result.revision())) {
            return formatted;
        }
        UUID previous = snippet.getFormattedContentId();
        snippet.finishFormat(formatted);
        return previous;
    }

    @Override
    public void fail(UUID id, int revision) {
        transaction.executeWithoutResult(
                status ->
                        snippets.findForUpdate(id)
                                .filter(snippet -> snippet.isFormatPending(revision))
                                .ifPresent(Snippet::failFormat));
    }

    private Optional<Snippet> findPending(UUID id, int revision) {
        return snippets.findById(id).filter(snippet -> snippet.isFormatPending(revision));
    }

    private void tryToDelete(UUID contentId) {
        try {
            assets.delete(contentId);
        } catch (ServiceUnavailableException e) {
            LOG.warn("No se pudo borrar un archivo que ya no se usa: {}", contentId, e);
        }
    }
}
