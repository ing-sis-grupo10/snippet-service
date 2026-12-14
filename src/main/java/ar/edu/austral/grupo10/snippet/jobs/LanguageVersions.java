package ar.edu.austral.grupo10.snippet.jobs;

import ar.edu.austral.grupo10.snippet.model.LanguageVersion;
import ar.edu.austral.grupo10.snippet.repository.LanguageVersionRepository;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

// #17. Cuando un lenguaje cambia de versión, sus snippets se vuelven a lintear: un código que antes
// valía puede dejar de valer, y al revés.
//
// No se hace apenas llega el aviso. Al actualizar el lenguaje sus réplicas se reemplazan de a una,
// y
// las viejas siguen tomando trabajos de la misma cola: responderían con el motor anterior. Por eso
// se espera a que pase un rato sin avisos.
@Component
class LanguageVersions {

    static final Duration SETTLE_TIME = Duration.ofMinutes(2);

    private static final Logger LOG = LoggerFactory.getLogger(LanguageVersions.class);

    private final LanguageVersionRepository versions;
    private final SnippetRepository snippets;
    private final TransactionTemplate transaction;

    LanguageVersions(
            LanguageVersionRepository versions,
            SnippetRepository snippets,
            TransactionTemplate transaction) {
        this.versions = versions;
        this.snippets = snippets;
        this.transaction = transaction;
    }

    void register(VersionAnnouncement announcement) {
        String language = announcement.language().toLowerCase(Locale.ROOT);
        String version = announcement.implementationVersion();
        transaction.executeWithoutResult(
                status ->
                        versions.findForUpdate(language)
                                .ifPresentOrElse(
                                        saved -> saved.announce(version),
                                        () ->
                                                versions.save(
                                                        new LanguageVersion(language, version))));
    }

    // Solo marca los snippets: de enviarlos se ocupa JobDispatcher, como con un cambio de reglas.
    void revalidate() {
        revalidate(Instant.now().minus(SETTLE_TIME));
    }

    void revalidate(Instant announcedBefore) {
        for (String language : versions.findToRevalidate(announcedBefore)) {
            transaction.executeWithoutResult(
                    status -> {
                        if (versions.markRevalidated(language, announcedBefore) == 1) {
                            snippets.startLint(language);
                            LOG.info("Nueva versión de {}: se revalidan sus snippets", language);
                        }
                    });
        }
    }
}
