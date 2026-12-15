package ar.edu.austral.grupo10.snippet.jobs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.LanguageClient;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.model.FormatStatus;
import ar.edu.austral.grupo10.snippet.model.LanguageVersion;
import ar.edu.austral.grupo10.snippet.model.LintStatus;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.repository.LanguageVersionRepository;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

// El ida y vuelta completo por un Redis real. El test hace de servicio de lenguaje: lee los pedidos
// y publica los resultados.
//
// El orden de las anotaciones importa: al terminar, primero se cierra el servicio y después Redis.
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = {
            "AUTH0_DOMAIN=test.example.com",
            "AUTH0_AUDIENCE=https://test-api",
            "background-jobs.enabled=true"
        })
@DirtiesContext
class BackgroundJobsTest {

    private static final String REQUESTS = "lint-requests.printscript";
    private static final String RESULTS = "lint-results";

    @Container @ServiceConnection
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @Autowired private BackgroundJobs jobs;
    @Autowired private SnippetRepository snippets;
    @Autowired private LanguageVersionRepository versions;
    @Autowired private StringRedisTemplate redis;
    @MockitoBean private AssetClient assets;
    @MockitoBean private Languages languages;

    @BeforeEach
    void setUp() {
        jobs.start();
        snippets.deleteAll();
        redis.delete(List.of(REQUESTS, RESULTS));
        when(languages.get(any())).thenReturn(mock(LanguageClient.class));
        when(assets.get(any())).thenReturn("println(1);");
    }

    private Snippet pendingLint() {
        Snippet snippet =
                new Snippet(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "auth0|ana",
                        "Hola",
                        "",
                        "printscript",
                        "1.1");
        snippet.finishFormat(UUID.randomUUID());
        snippet.startLint();
        return snippets.save(snippet);
    }

    private List<String> payloads(String stream) {
        return redis.<String, String>opsForStream().range(stream, Range.unbounded()).stream()
                .map(message -> message.getValue().get("payload"))
                .toList();
    }

    private void answer(String result) {
        redis.opsForStream().add(RESULTS, Map.of("payload", result));
    }

    private static String valid(Snippet snippet) {
        return "{\"language\":\"printscript\",\"snippetId\":\"%s\",\"revision\":1,"
                        .formatted(snippet.getId())
                + "\"status\":\"VALID\",\"violations\":[],\"error\":null}";
    }

    private void awaitStatus(Snippet snippet, LintStatus status) {
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(
                        () ->
                                assertThat(
                                                snippets.findById(snippet.getId())
                                                        .orElseThrow()
                                                        .getLintStatus())
                                        .isEqualTo(status));
    }

    @Test
    void aPendingSnippetIsSentAndItsResultIsSaved() {
        Snippet snippet = pendingLint();

        await().atMost(Duration.ofSeconds(20)).until(() -> payloads(REQUESTS).size() == 1);
        assertThat(payloads(REQUESTS).getFirst())
                .contains(snippet.getId().toString(), "\"revision\":1", "println(1);");

        answer(valid(snippet));
        awaitStatus(snippet, LintStatus.VALID);
        await().atMost(Duration.ofSeconds(20)).until(() -> payloads(RESULTS).isEmpty());
        assertThat(snippets.findById(snippet.getId()).orElseThrow().getFormatStatus())
                .isEqualTo(FormatStatus.DONE);
    }

    @Test
    void whatArrivesWhileTheServiceIsDownIsSavedWhenItStarts() {
        jobs.stop();
        Snippet snippet = pendingLint();
        answer(valid(snippet));

        jobs.start();
        awaitStatus(snippet, LintStatus.VALID);
    }

    @Test
    void anUnreadableResultIsDiscardedAndTheRestContinue() {
        Snippet snippet = pendingLint();
        answer("esto no es json");
        answer("null");
        answer("{\"revision\":1}");
        answer(valid(snippet));

        awaitStatus(snippet, LintStatus.VALID);
        await().atMost(Duration.ofSeconds(20)).until(() -> payloads(RESULTS).isEmpty());
    }

    // #17. La revalidación se prueba en LanguageVersionsTest; acá, que el aviso llega.
    @Test
    void theVersionOfALanguageIsRegistered() {
        redis.opsForStream().add("language-versions", Map.of("payload", "{\"language\":\"x\"}"));
        redis.opsForStream()
                .add(
                        "language-versions",
                        Map.of(
                                "payload",
                                "{\"language\":\"printscript\",\"implementationVersion\":\"3.2.0\"}"));

        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(
                        () ->
                                assertThat(versions.findById("printscript"))
                                        .get()
                                        .extracting(LanguageVersion::getImplementationVersion)
                                        .isEqualTo("3.2.0"));
        await().atMost(Duration.ofSeconds(20)).until(() -> payloads("language-versions").isEmpty());
        assertThat(versions.existsById("x")).isFalse();
    }

    // Una regla más larga que su columna: la base la rechaza siempre.
    @Test
    void aResultTheDatabaseRejectsMarksTheSnippetAsFailed() {
        Snippet snippet = pendingLint();
        String tooLong = "x".repeat(300);
        answer(
                "{\"snippetId\":\"%s\",\"revision\":1,\"status\":\"INVALID\",\"violations\":["
                                .formatted(snippet.getId())
                        + "{\"rule\":\"%s\",\"message\":\"m\",\"line\":1,\"column\":1}]}"
                                .formatted(tooLong));

        awaitStatus(snippet, LintStatus.FAILED);
    }

    @Test
    void everyJobHasAnIdToFollowItInTheLogs() {
        pendingLint();

        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(
                        () ->
                                assertThat(
                                                redis.<String, String>opsForStream()
                                                        .range(REQUESTS, Range.unbounded()))
                                        .isNotEmpty()
                                        .allSatisfy(
                                                message ->
                                                        assertThat(message.getValue())
                                                                .containsKey("requestId")));
    }
}
