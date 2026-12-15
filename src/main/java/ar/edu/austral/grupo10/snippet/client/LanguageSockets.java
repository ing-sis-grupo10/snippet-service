package ar.edu.austral.grupo10.snippet.client;

import ar.edu.austral.grupo10.snippet.config.RequestIdFilter;
import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;

// Abre la ejecución en vivo de un lenguaje: el WebSocket /run de su servicio.
@Component
public class LanguageSockets {

    private static final int CONNECT_SECONDS = 5;

    private final StandardWebSocketClient client = new StandardWebSocketClient();
    private final Map<String, URI> uris = new TreeMap<>();

    public LanguageSockets(LanguageProperties properties) {
        // http://... pasa a ser ws://..., y https://... a wss://...
        properties
                .languages()
                .forEach(
                        (name, language) ->
                                uris.put(
                                        name.toLowerCase(Locale.ROOT),
                                        URI.create(
                                                language.url().replaceFirst("^http", "ws")
                                                        + "/run")));
    }

    public WebSocketSession open(String language, WebSocketHandler handler) {
        URI uri = uris.get(language.toLowerCase(Locale.ROOT));
        if (uri == null) {
            throw new LanguageRequestException("Lenguaje no soportado: " + language);
        }
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        String requestId = MDC.get(RequestIdFilter.MDC_KEY);
        if (requestId != null) {
            headers.set(RequestIdFilter.HEADER, requestId);
        }
        try {
            return client.execute(handler, headers, uri).get(CONNECT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            throw new ServiceUnavailableException(language, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException(language, e);
        }
    }
}
