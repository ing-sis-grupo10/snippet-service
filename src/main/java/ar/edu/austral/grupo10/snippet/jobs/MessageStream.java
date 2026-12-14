package ar.edu.austral.grupo10.snippet.jobs;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

// Un stream que publican los servicios de lenguaje. Cada mensaje lo recibe una sola réplica de
// snippet-service y queda
// pendiente hasta que se confirma.
class MessageStream {

    static final Duration MAX_WAIT = Duration.ofSeconds(2);

    private static final String GROUP = "snippet-service";
    private static final Duration RETRY_AFTER = Duration.ofSeconds(30);
    private static final int ABANDONED_BATCH = 10;

    private final StreamOperations<String, String, String> streams;
    private final String name;
    private final String consumer = UUID.randomUUID().toString();

    MessageStream(StringRedisTemplate redis, String name) {
        this.streams = redis.opsForStream();
        this.name = name;
    }

    // Crea el grupo si no existe. Desde 0: incluye lo que se haya publicado antes de crearlo.
    void prepare() {
        try {
            streams.createGroup(name, ReadOffset.from("0"), GROUP);
        } catch (RedisSystemException e) {
            String message = NestedExceptionUtils.getMostSpecificCause(e).getMessage();
            if (message == null || !message.contains("BUSYGROUP")) {
                throw e;
            }
        }
    }

    // Primero los que alguien tomó y no confirmó; si no hay, espera un rato uno nuevo.
    Optional<MapRecord<String, String, String>> next() {
        return nextAbandoned().or(this::nextNew);
    }

    // También lo borra: ya está guardado en la base.
    void complete(MapRecord<String, String, String> message) {
        streams.acknowledge(name, GROUP, message.getId());
        streams.delete(name, message.getId());
    }

    private Optional<MapRecord<String, String, String>> nextAbandoned() {
        for (PendingMessage message :
                streams.pending(name, GROUP, Range.unbounded(), ABANDONED_BATCH, RETRY_AFTER)) {
            List<MapRecord<String, String, String>> claimed =
                    streams.claim(name, GROUP, consumer, RETRY_AFTER, message.getId());
            if (!claimed.isEmpty()) {
                return Optional.of(claimed.getFirst());
            }
        }
        return Optional.empty();
    }

    private Optional<MapRecord<String, String, String>> nextNew() {
        List<MapRecord<String, String, String>> messages =
                streams.read(
                        Consumer.from(GROUP, consumer),
                        StreamReadOptions.empty().count(1).block(MAX_WAIT),
                        StreamOffset.create(name, ReadOffset.lastConsumed()));
        return messages == null ? Optional.empty() : messages.stream().findFirst();
    }
}
