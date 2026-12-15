package ar.edu.austral.grupo10.snippet.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.Role;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.model.TestCase;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import ar.edu.austral.grupo10.snippet.repository.TestCaseRepository;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.TestSocketUtils;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.handler.TextWebSocketHandler;

// El navegador y el servicio de lenguaje son WebSockets de verdad. El lenguaje, de mentira, lo
// atiende el mismo servidor en /fake/run: guarda lo que recibe y contesta lo que le pide el test.
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
@Import(LiveExecutionTest.FakeLanguage.class)
class LiveExecutionTest {

    private static final int PORT = TestSocketUtils.findAvailableTcpPort();
    private static final Inbox LANGUAGE = new Inbox();
    private static final String ANA = "auth0|ana";

    @Autowired private SnippetRepository snippets;
    @Autowired private TestCaseRepository testCases;
    @MockitoBean private AssetClient assets;
    @MockitoBean private PermissionClient permissions;
    @MockitoBean private JwtDecoder decoder;

    private final Inbox browser = new Inbox();
    private Snippet snippet;

    @DynamicPropertySource
    static void ports(DynamicPropertyRegistry registry) {
        registry.add("server.port", () -> PORT);
        registry.add("languages.printscript.url", () -> "http://localhost:" + PORT + "/fake");
    }

    // Una punta de la conexión: guarda los mensajes que le llegan.
    private static final class Inbox extends TextWebSocketHandler {
        private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        private volatile WebSocketSession session;

        @Override
        public void afterConnectionEstablished(WebSocketSession opened) {
            session = opened;
        }

        @Override
        protected void handleTextMessage(WebSocketSession from, TextMessage message) {
            messages.add(message.getPayload());
        }

        @Override
        public void afterConnectionClosed(WebSocketSession from, CloseStatus status) {
            if (from == session) {
                messages.add("closed " + status.getCode());
            }
        }

        String next() throws InterruptedException {
            return messages.poll(5, TimeUnit.SECONDS);
        }

        void send(String message) throws Exception {
            session.sendMessage(new TextMessage(message));
        }
    }

    @TestConfiguration
    static class FakeLanguage {

        @Bean
        WebSocketConfigurer fakeLanguageEndpoint() {
            return registry -> registry.addHandler(LANGUAGE, "/fake/run");
        }

        @Bean
        @Order(0)
        SecurityFilterChain fakeLanguageSecurity(HttpSecurity http) throws Exception {
            return http.securityMatcher("/fake/**")
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                    .build();
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        LANGUAGE.session = null;
        LANGUAGE.messages.clear();
        snippet =
                snippets.save(
                        new Snippet(
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                ANA,
                                "Hola",
                                "",
                                "printscript",
                                "1.1"));
        when(assets.get(snippet.getContentId())).thenReturn("codigo");
        when(permissions.roleOf(any(), any())).thenReturn(Optional.empty());
        when(permissions.roleOf(ANA, snippet.getId())).thenReturn(Optional.of(Role.READ));
        when(decoder.decode("de-ana")).thenReturn(token(ANA, "read:snippets"));
        when(decoder.decode("de-otro")).thenReturn(token("auth0|otro", "read:snippets"));
        when(decoder.decode("sin-permiso")).thenReturn(token(ANA, "openid"));
        when(decoder.decode("vencido")).thenThrow(new BadJwtException("vencido"));
        connect(snippet.getId().toString(), new WebSocketHttpHeaders());
    }

    @AfterEach
    void cleanUp() throws Exception {
        browser.session.close();
        testCases.deleteAll();
        snippets.deleteAll();
    }

    private void connect(String id, WebSocketHttpHeaders headers) throws Exception {
        URI uri = URI.create("ws://localhost:" + PORT + "/snippets/" + id + "/run");
        new StandardWebSocketClient().execute(browser, headers, uri).get(5, TimeUnit.SECONDS);
    }

    private static Jwt token(String userId, String scope) {
        return Jwt.withTokenValue("x")
                .header("alg", "none")
                .subject(userId)
                .claim("scope", scope)
                .build();
    }

    private static String start(String token) {
        return "{\"type\":\"start\",\"token\":\"" + token + "\"}";
    }

    @Test
    void carriesOutputsAndInputsBothWays() throws Exception {
        browser.send(start("de-ana"));
        assertThat(LANGUAGE.next())
                .contains("\"type\":\"start\"", "\"content\":\"codigo\"", "\"version\":\"1.1\"")
                .doesNotContain("de-ana");

        LANGUAGE.send("{\"type\":\"output\",\"text\":\"hola\"}");
        assertThat(browser.next()).contains("\"output\"", "\"hola\"");
        LANGUAGE.send("{\"type\":\"input\",\"text\":\"nombre\"}");
        assertThat(browser.next()).contains("\"input\"", "\"nombre\"");

        browser.send("{\"type\":\"input\",\"value\":\"Ana\"}");
        assertThat(LANGUAGE.next()).contains("\"input\"", "\"Ana\"");

        LANGUAGE.send("{\"type\":\"end\",\"error\":null}");
        assertThat(browser.next()).contains("\"end\"");
        LANGUAGE.session.close();
        assertThat(browser.next()).isEqualTo("closed 1000");
    }

    @Test
    void aTestSendsItsDataAndSavesTheResult() throws Exception {
        TestCase test =
                testCases.save(new TestCase(snippet, "Saluda", List.of("Juan"), List.of("Hola")));

        browser.send(
                "{\"type\":\"start\",\"token\":\"de-ana\",\"testId\":\"" + test.getId() + "\"}");
        assertThat(LANGUAGE.next())
                .contains("\"inputs\":[\"Juan\"]", "\"expectedOutputs\":[\"Hola\"]");
        LANGUAGE.send("{\"type\":\"output\",\"text\":\"Chau\"}");
        LANGUAGE.send("{\"type\":\"end\",\"error\":null,\"passed\":false}");

        assertThat(browser.next()).contains("\"Chau\"");
        assertThat(browser.next()).contains("\"passed\":false");
        TestCase saved = testCases.findById(test.getId()).orElseThrow();
        assertThat(saved.getLastOutputs()).containsExactly("Chau");
        assertThat(saved.getLastRunAt()).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"vencido", "sin-permiso", ""})
    void withoutAValidTokenNothingRuns(String token) throws Exception {
        browser.send(start(token));

        assertThat(browser.next()).contains("La sesión no es válida");
        assertThat(browser.next()).isEqualTo("closed 1000");
        assertThat(LANGUAGE.session).isNull();
    }

    @Test
    void withoutAccessTheSnippetDoesNotExist() throws Exception {
        browser.send(start("de-otro"));

        assertThat(browser.next()).contains("No se encontró el snippet");
        assertThat(LANGUAGE.session).isNull();
    }

    @Test
    void anInvalidIdIsReported() throws Exception {
        browser.session.close();
        browser.next();
        connect("no-es-un-id", new WebSocketHttpHeaders());
        browser.send(start("de-ana"));

        assertThat(browser.next()).contains("El id del snippet no es válido");
    }

    @Test
    void ifTheLanguageFailsTheUserIsTold() throws Exception {
        browser.send(start("de-ana"));
        LANGUAGE.next();

        LANGUAGE.session.close(CloseStatus.SERVER_ERROR);

        assertThat(browser.next()).contains("Se cortó la conexión con el lenguaje");
        assertThat(browser.next()).isEqualTo("closed 1000");
    }

    @Test
    void ifTheUserLeavesTheLanguageIsDisconnected() throws Exception {
        browser.send(start("de-ana"));
        LANGUAGE.next();

        browser.session.close();

        await().atMost(Duration.ofSeconds(5)).until(() -> !LANGUAGE.session.isOpen());
    }

    @Test
    void theRequestIdReachesTheLanguage() throws Exception {
        browser.session.close();
        browser.next();
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.set("X-Request-Id", "abc-123");
        connect(snippet.getId().toString(), headers);
        browser.send(start("de-ana"));
        LANGUAGE.next();

        assertThat(LANGUAGE.session.getHandshakeHeaders().getFirst("X-Request-Id"))
                .isEqualTo("abc-123");
    }

    @ParameterizedTest
    @ValueSource(strings = {"no es json", "null", "{}", "{\"type\":\"input\",\"value\":\"antes\"}"})
    void rejectsWhatItDoesNotUnderstand(String message) throws Exception {
        browser.send(message);

        assertThat(browser.next()).isEqualTo("closed 1007");
    }

    @Test
    void otherPagesCannotConnect() {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.setOrigin("http://otro-sitio.com");

        assertThatThrownBy(() -> connect(snippet.getId().toString(), headers))
                .isInstanceOf(ExecutionException.class);
    }
}
