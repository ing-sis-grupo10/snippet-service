package ar.edu.austral.grupo10.snippet.live;

import ar.edu.austral.grupo10.snippet.config.RequestIdFilter;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

// El requestId dura lo que el pedido HTTP que abre la conexión: se guarda para lo que sigue.
class KeepRequestId implements HandshakeInterceptor {

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler handler,
            Map<String, Object> attributes) {
        String id = MDC.get(RequestIdFilter.MDC_KEY);
        if (id != null) {
            attributes.put(RequestIdFilter.MDC_KEY, id);
        }
        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler handler,
            Exception error) {
        // Nada que hacer.
    }
}
