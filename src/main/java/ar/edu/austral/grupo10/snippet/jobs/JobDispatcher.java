package ar.edu.austral.grupo10.snippet.jobs;

import ar.edu.austral.grupo10.snippet.client.ContentNotFoundException;
import ar.edu.austral.grupo10.snippet.client.LanguageRequestException;
import ar.edu.austral.grupo10.snippet.client.ServiceUnavailableException;
import ar.edu.austral.grupo10.snippet.config.RequestIdFilter;
import ar.edu.austral.grupo10.snippet.model.PendingJob;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

// Manda a la cola lo que en la base figura como pendiente. La base es la que sabe qué falta: si
// Redis está caído o el servicio se reinicia a la mitad, en la próxima vuelta sigue desde donde
// quedó.
//
// Primero se publica y después se anota. Si se corta en el medio, el trabajo se manda dos veces,
// que
// no hace daño: el segundo resultado se descarta. Al revés, se perdería.
@Component
class JobDispatcher {

    // Si en este tiempo no hubo respuesta, se supone que el mensaje se perdió y se manda de nuevo.
    static final Duration RESEND_AFTER = Duration.ofMinutes(10);

    private static final Logger LOG = LoggerFactory.getLogger(JobDispatcher.class);

    private final List<BackgroundOperation<?>> operations;
    private final JobStreams streams;

    JobDispatcher(List<BackgroundOperation<?>> operations, JobStreams streams) {
        this.operations = operations;
        this.streams = streams;
    }

    void dispatch() {
        operations.forEach(this::dispatch);
    }

    private void dispatch(BackgroundOperation<?> operation) {
        // Si falta un servicio se espera a la próxima vuelta, pero solo para ese lenguaje.
        Set<String> unavailable = new HashSet<>();
        for (PendingJob job : operation.pending(Instant.now().minus(RESEND_AFTER))) {
            if (unavailable.contains(job.language())) {
                continue;
            }
            // Nadie pidió este trabajo por HTTP: se le da un identificador propio.
            String id = UUID.randomUUID().toString();
            try (var ignored = MDC.putCloseable(RequestIdFilter.MDC_KEY, id)) {
                send(operation, job);
            } catch (ContentNotFoundException | LanguageRequestException e) {
                // El problema es de este snippet: se lo saltea, para no frenar al resto.
                LOG.error("No se puede procesar {} ({})", job, operation.name(), e);
                operation.fail(job.id(), job.revision());
            } catch (ServiceUnavailableException e) {
                LOG.warn("{} de {} queda para después", operation.name(), job.language(), e);
                unavailable.add(job.language());
            }
        }
    }

    private void send(BackgroundOperation<?> operation, PendingJob job) {
        operation
                .request(job)
                .ifPresent(
                        request -> {
                            streams.publish(
                                    operation.name() + "-requests." + job.language(), request);
                            operation.markSent(job);
                        });
    }
}
