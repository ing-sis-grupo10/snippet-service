package ar.edu.austral.grupo10.snippet.live;

import ar.edu.austral.grupo10.snippet.client.TestRunResult;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.json.JsonMapper;

// Recibe lo que manda el servicio de lenguaje durante una ejecución y se lo pasa al navegador.
class LiveExecution extends TextWebSocketHandler {

    private static final Logger LOG = LoggerFactory.getLogger(LiveExecution.class);

    private final WebSocketSession browser;
    private final JsonMapper json;
    private final Consumer<TestRunResult> onTestResult;
    private final List<String> outputs = new ArrayList<>();

    private volatile boolean finished;

    LiveExecution(WebSocketSession browser, JsonMapper json, Consumer<TestRunResult> onTestResult) {
        this.browser = browser;
        this.json = json;
        this.onTestResult = onTestResult;
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message)
            throws IOException {
        LanguageMessage content = json.readValue(message.getPayload(), LanguageMessage.class);
        if (content.isOutput()) {
            outputs.add(content.text());
        }
        if (content.isEnd()) {
            finished = true;
            save(content);
        }
        browser.sendMessage(new TextMessage(json.writeValueAsString(content)));
    }

    // Si el lenguaje se va sin haber mandado el final, hay que avisarle al usuario.
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status)
            throws IOException {
        if (!finished && browser.isOpen()) {
            LanguageMessage failure =
                    LanguageMessage.failure("Se cortó la conexión con el lenguaje");
            browser.sendMessage(new TextMessage(json.writeValueAsString(failure)));
        }
        close(browser);
    }

    // Guardar el resultado es secundario: si falla, el usuario igual ve cómo terminó.
    private void save(LanguageMessage end) {
        if (end.passed() == null) {
            return;
        }
        try {
            onTestResult.accept(new TestRunResult(end.passed(), List.copyOf(outputs), end.error()));
        } catch (RuntimeException e) {
            LOG.error("No se pudo guardar el resultado del test", e);
        }
    }

    private static void close(WebSocketSession session) {
        try {
            session.close(CloseStatus.NORMAL);
        } catch (IOException e) {
            LOG.debug("La conexión ya estaba cerrada", e);
        }
    }
}
