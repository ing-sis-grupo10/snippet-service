package ar.edu.austral.grupo10.snippet.jobs;

import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.connection.stream.MapRecord;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// Guarda los resultados de una operación. Confirma recién después de guardar: si algo falla en el
// medio, el mensaje se vuelve a entregar.
class ResultConsumer<R extends JobResult> {

    private static final Logger LOG = LoggerFactory.getLogger(ResultConsumer.class);

    private final BackgroundOperation<R> operation;
    private final ResultStream stream;
    private final JsonMapper json;

    ResultConsumer(BackgroundOperation<R> operation, ResultStream stream, JsonMapper json) {
        this.operation = operation;
        this.stream = stream;
        this.json = json;
    }

    void prepare() {
        stream.prepare();
    }

    void processNext() {
        stream.next()
                .ifPresent(
                        message -> {
                            read(message).ifPresent(this::save);
                            stream.complete(message);
                        });
    }

    private void save(R result) {
        try {
            operation.complete(result);
        } catch (DataIntegrityViolationException e) {
            // La base no acepta este resultado, y no lo va a aceptar después.
            LOG.error("No se puede guardar el {} de {}", operation.name(), result.id(), e);
            operation.fail(result.id(), result.revision());
        }
    }

    // Vacío si no respeta el contrato: no se sabe a qué snippet responde, así que se descarta.
    private Optional<R> read(MapRecord<String, String, String> message) {
        try {
            String payload = message.getValue().getOrDefault(JobStreams.PAYLOAD, "");
            R result = json.readValue(payload, operation.resultType());
            if (result != null && result.id() != null && result.revision() != null) {
                return Optional.of(result);
            }
            LOG.error("Resultado de {} incompleto: {}", operation.name(), message.getId());
        } catch (JacksonException e) {
            LOG.error("Resultado de {} ilegible: {}", operation.name(), message.getId(), e);
        }
        return Optional.empty();
    }
}
