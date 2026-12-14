package ar.edu.austral.grupo10.snippet.jobs;

import java.util.Map;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

// Publica en Redis Streams. Cada mensaje lleva su JSON en el campo "payload" (contracts.md).
@Component
class JobStreams {

    static final String PAYLOAD = "payload";

    private final StringRedisTemplate redis;
    private final JsonMapper json;

    JobStreams(StringRedisTemplate redis, JsonMapper json) {
        this.redis = redis;
        this.json = json;
    }

    void publish(String stream, Object message) {
        redis.opsForStream().add(stream, Map.of(PAYLOAD, json.writeValueAsString(message)));
    }
}
