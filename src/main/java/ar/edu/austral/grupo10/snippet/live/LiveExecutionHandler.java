package ar.edu.austral.grupo10.snippet.live;

import ar.edu.austral.grupo10.snippet.client.LanguageRequestException;
import ar.edu.austral.grupo10.snippet.client.LanguageSockets;
import ar.edu.austral.grupo10.snippet.client.ServiceUnavailableException;
import ar.edu.austral.grupo10.snippet.config.RequestIdFilter;
import ar.edu.austral.grupo10.snippet.dto.SnippetDetail;
import ar.edu.austral.grupo10.snippet.service.SnippetNotFoundException;
import ar.edu.austral.grupo10.snippet.service.SnippetService;
import ar.edu.austral.grupo10.snippet.service.TestCaseNotFoundException;
import ar.edu.austral.grupo10.snippet.service.TestCaseService;
import ar.edu.austral.grupo10.snippet.service.TestRun;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// #9 y #10: ejecuta un snippet, o uno de sus tests, en vivo. Una conexión es una ejecución.
@Component
class LiveExecutionHandler extends TextWebSocketHandler {

    static final String PATH = "/snippets/{id}/run";

    private static final Logger LOG = LoggerFactory.getLogger(LiveExecutionHandler.class);
    private static final int MAX_MESSAGE_BYTES = 1024 * 1024;
    private static final UriTemplate TEMPLATE = new UriTemplate(PATH);

    private final LiveUser user;
    private final SnippetService snippets;
    private final TestCaseService tests;
    private final LanguageSockets languages;
    private final JsonMapper json;
    // Por cada navegador conectado, su conexión con el servicio de lenguaje.
    private final Map<String, WebSocketSession> executions = new ConcurrentHashMap<>();

    LiveExecutionHandler(
            LiveUser user,
            SnippetService snippets,
            TestCaseService tests,
            LanguageSockets languages,
            JsonMapper json) {
        this.user = user;
        this.snippets = snippets;
        this.tests = tests;
        this.languages = languages;
        this.json = json;
    }

    @Override
    protected void handleTextMessage(WebSocketSession browser, TextMessage message)
            throws IOException {
        ClientMessage content = read(message);
        WebSocketSession language = executions.get(browser.getId());
        if (content != null && "start".equals(content.type()) && language == null) {
            start(browser, content);
        } else if (content != null
                && "input".equals(content.type())
                && content.value() != null
                && language != null) {
            send(language, Map.of("type", "input", "value", content.value()));
        } else {
            browser.close(CloseStatus.BAD_DATA);
        }
    }

    // Si el usuario se va, se corta también la conexión con el lenguaje, que frena la ejecución.
    @Override
    public void afterConnectionClosed(WebSocketSession browser, CloseStatus status)
            throws IOException {
        WebSocketSession language = executions.remove(browser.getId());
        if (language != null) {
            language.close(CloseStatus.NORMAL);
        }
    }

    private void start(WebSocketSession browser, ClientMessage request) throws IOException {
        String requestId = (String) browser.getAttributes().get(RequestIdFilter.MDC_KEY);
        try (var ignored = MDC.putCloseable(RequestIdFilter.MDC_KEY, requestId)) {
            connect(browser, request);
            LOG.info("Ejecución en vivo iniciada");
        } catch (NotAuthenticatedException
                | SnippetNotFoundException
                | TestCaseNotFoundException
                | LanguageRequestException e) {
            fail(browser, e.getMessage());
        } catch (ServiceUnavailableException e) {
            LOG.error(e.getMessage(), e);
            fail(browser, e.getMessage());
        } catch (RuntimeException e) {
            LOG.error("Error inesperado en una ejecución en vivo", e);
            fail(browser, "Error interno");
        }
    }

    private void connect(WebSocketSession browser, ClientMessage request) throws IOException {
        String userId = user.authenticate(request.token());
        UUID snippetId = snippetId(browser.getUri());
        if (request.testId() == null) {
            SnippetDetail snippet = snippets.get(userId, snippetId);
            LiveExecution execution = new LiveExecution(browser, json, result -> {});
            open(browser, execution, snippet.language(), StartMessage.of(snippet));
        } else {
            TestRun test = tests.prepareRun(userId, snippetId, request.testId());
            LiveExecution execution =
                    new LiveExecution(browser, json, result -> tests.recordRun(test, result));
            open(browser, execution, test.language(), StartMessage.of(test));
        }
    }

    private void open(
            WebSocketSession browser,
            LiveExecution execution,
            String language,
            StartMessage message)
            throws IOException {
        WebSocketSession session = languages.open(language, execution);
        session.setTextMessageSizeLimit(MAX_MESSAGE_BYTES);
        send(session, message);
        executions.put(browser.getId(), session);
        // Si el usuario se fue mientras se conectaba, nadie más va a cortar la ejecución.
        if (!browser.isOpen()) {
            afterConnectionClosed(browser, CloseStatus.NORMAL);
        }
    }

    private void fail(WebSocketSession browser, String reason) throws IOException {
        send(browser, LanguageMessage.failure(reason));
        browser.close(CloseStatus.NORMAL);
    }

    private void send(WebSocketSession session, Object message) throws IOException {
        session.sendMessage(new TextMessage(json.writeValueAsString(message)));
    }

    private static UUID snippetId(URI uri) {
        String id = TEMPLATE.match(uri.getPath()).get("id");
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new LanguageRequestException("El id del snippet no es válido");
        }
    }

    private ClientMessage read(TextMessage message) {
        try {
            return json.readValue(message.getPayload(), ClientMessage.class);
        } catch (JacksonException e) {
            return null;
        }
    }
}
