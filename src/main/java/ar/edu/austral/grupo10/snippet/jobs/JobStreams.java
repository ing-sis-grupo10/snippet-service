package ar.edu.austral.grupo10.snippet.jobs;

import ar.edu.austral.grupo10.snippet.config.RequestIdFilter;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

// Publica en Redis Streams. Cada mensaje lleva su JSON en el campo "payload" (contracts.md) y, si
// hay, el identificador del trabajo en "requestId".
@Component
class JobStreams {

    static final String PAYLOAD = "payload";
    static final String REQUEST_ID = "requestId";

    private final StringRedisTemplate redis;
    private final JsonMapper json;

    JobStreams(StringRedisTemplate redis, JsonMapper json) {
        this.redis = redis;
        this.json = json;
    }

    void publish(String stream, Object message) {
        Map<String, String> fields = new HashMap<>();
        fields.put(PAYLOAD, json.writeValueAsString(message));
        String requestId = MDC.get(RequestIdFilter.MDC_KEY);
        if (requestId != null) {
            fields.put(REQUEST_ID, requestId);
        }
        redis.opsForStream().add(stream, fields);
    }
}
