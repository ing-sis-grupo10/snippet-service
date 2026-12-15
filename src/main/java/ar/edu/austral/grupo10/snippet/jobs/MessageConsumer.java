package ar.edu.austral.grupo10.snippet.jobs;

import ar.edu.austral.grupo10.snippet.config.RequestIdFilter;
import java.util.Optional;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.data.redis.connection.stream.MapRecord;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// Lee los mensajes de un stream y se los pasa a quien los procesa. Confirma recién después: si algo
// falla en el medio, el mensaje se vuelve a entregar.
class MessageConsumer<M extends StreamMessage> {

    private static final Logger LOG = LoggerFactory.getLogger(MessageConsumer.class);

    private final MessageStream stream;
    private final Class<M> type;
    private final Consumer<M> handler;
    private final JsonMapper json;

    MessageConsumer(MessageStream stream, Class<M> type, Consumer<M> handler, JsonMapper json) {
        this.stream = stream;
        this.type = type;
        this.handler = handler;
        this.json = json;
    }

    void prepare() {
        stream.prepare();
    }

    void processNext() {
        stream.next()
                .ifPresent(
                        message -> {
                            String id = message.getValue().get(JobStreams.REQUEST_ID);
                            try (var ignored = MDC.putCloseable(RequestIdFilter.MDC_KEY, id)) {
                                read(message).ifPresent(handler);
                                stream.complete(message);
                            }
                        });
    }

    // Vacío si no respeta el contrato: no se puede procesar ni ahora ni después, así que se
    // descarta.
    private Optional<M> read(MapRecord<String, String, String> message) {
        try {
            String payload = message.getValue().getOrDefault(JobStreams.PAYLOAD, "");
            M content = json.readValue(payload, type);
            if (content != null && content.isUsable()) {
                return Optional.of(content);
            }
            LOG.error("Mensaje incompleto en {}: {}", message.getStream(), message.getId());
        } catch (JacksonException e) {
            LOG.error("Mensaje ilegible en {}: {}", message.getStream(), message.getId(), e);
        }
        return Optional.empty();
    }
}
