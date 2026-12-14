package ar.edu.austral.grupo10.snippet.jobs;

import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;

// Guarda los resultados de una operación.
record ResultHandler<R extends JobResult>(BackgroundOperation<R> operation) implements Consumer<R> {

    private static final Logger LOG = LoggerFactory.getLogger(ResultHandler.class);

    @Override
    public void accept(R result) {
        try {
            operation.complete(result);
        } catch (DataIntegrityViolationException e) {
            // La base no acepta este resultado, y no lo va a aceptar después.
            LOG.error("No se puede guardar el {} de {}", operation.name(), result.id(), e);
            operation.fail(result.id(), result.revision());
        }
    }
}
