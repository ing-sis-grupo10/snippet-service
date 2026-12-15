package ar.edu.austral.grupo10.snippet.live;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
class LiveConfig implements WebSocketConfigurer {

    private final LiveExecutionHandler handler;
    private final List<String> allowedOrigins;

    LiveConfig(
            LiveExecutionHandler handler,
            @Value("${cors.allowed-origins}") List<String> allowedOrigins) {
        this.handler = handler;
        this.allowedOrigins = allowedOrigins;
    }

    // Los WebSockets no pasan por CORS: acá se indica qué otras páginas pueden conectarse. Las del
    // propio dominio siempre pueden.
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, LiveExecutionHandler.PATH)
                .addInterceptors(new KeepRequestId())
                .setAllowedOrigins(allowedOrigins.toArray(String[]::new));
    }
}
