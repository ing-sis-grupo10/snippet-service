package ar.edu.austral.grupo10.snippet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.LanguageClient;
import ar.edu.austral.grupo10.snippet.client.LanguageInfo;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.Role;
import ar.edu.austral.grupo10.snippet.client.ServiceUnavailableException;
import ar.edu.austral.grupo10.snippet.client.TestRunResult;
import ar.edu.austral.grupo10.snippet.dto.SnippetDetail;
import ar.edu.austral.grupo10.snippet.dto.SnippetRequest;
import ar.edu.austral.grupo10.snippet.dto.TestCaseRequest;
import ar.edu.austral.grupo10.snippet.model.Rule;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.model.TestStatus;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import ar.edu.austral.grupo10.snippet.repository.TestCaseRepository;
import ar.edu.austral.grupo10.snippet.repository.UserRulesRepository;
import com.zaxxer.hikari.HikariDataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

// Qué queda guardado si algo falla en cada paso. El asset-service se reemplaza por un mapa, para
// poder mirar qué archivos hay.
@SpringBootTest(properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
class SnippetServiceFailuresTest {

    private static final String ANA = "auth0|ana";
    private static final RuntimeException DOWN =
            new ServiceUnavailableException("prueba", new IllegalStateException());

    @Autowired private SnippetService service;
    @Autowired private TestCaseService tests;
    @Autowired private RuleService rules;
    @Autowired private UserRulesRepository userRules;
    @Autowired private TestCaseRepository testCases;
    @Autowired private HikariDataSource dataSource;

    @MockitoSpyBean private SnippetRepository repository;
    @MockitoBean private AssetClient assets;
    @MockitoBean private PermissionClient permissions;
    @MockitoBean private Languages languages;

    private final LanguageClient language = mock(LanguageClient.class);
    private final Map<UUID, String> files = new ConcurrentHashMap<>();

    // Conexiones a la base en uso cada vez que se llamó a otro servicio.
    private final List<Integer> connectionsDuringCalls = new ArrayList<>();

    @BeforeEach
    void setUp() {
        testCases.deleteAll();
        repository.deleteAll();
        userRules.deleteAll();
        when(languages.get(any())).thenReturn(language);
        when(language.language()).thenReturn("printscript");

        doAnswer(during(i -> files.put(i.getArgument(0), i.getArgument(1))))
                .when(assets)
                .put(any(), anyString());
        doAnswer(during(i -> files.get(i.<UUID>getArgument(0)))).when(assets).get(any());
        doAnswer(during(i -> files.remove(i.<UUID>getArgument(0)))).when(assets).delete(any());
        doAnswer(during(i -> null)).when(permissions).grant(anyString(), any(), any());
        doAnswer(during(i -> null)).when(permissions).deleteBySnippet(any());
        doAnswer(during(i -> Optional.of(Role.OWNER))).when(permissions).roleOf(anyString(), any());
        doAnswer(during(i -> null)).when(language).validate(anyString(), anyString());
        doAnswer(during(i -> List.of())).when(language).lint(anyString(), anyString(), any());
        doAnswer(during(i -> "println(1);")).when(language).format(anyString(), anyString(), any());
        doAnswer(during(i -> new LanguageInfo("printscript", List.of("1.1"), "1.1", "ps")))
                .when(language)
                .info();
        doAnswer(during(i -> List.of())).when(language).rules(any(), anyString());
        doAnswer(during(i -> null)).when(language).checkRules(any(), anyString(), any());
        doAnswer(during(i -> new TestRunResult(true, List.of(), null)))
                .when(language)
                .runTest(anyString(), anyString(), any(), any());
    }

    private Answer<Object> during(Answer<Object> answer) {
        return invocation -> {
            connectionsDuringCalls.add(dataSource.getHikariPoolMXBean().getActiveConnections());
            return answer.answer(invocation);
        };
    }

    private static SnippetRequest request(String name, String content) {
        return new SnippetRequest(name, "", "printscript", "1.1", content);
    }

    private UUID createOriginal() {
        return service.create(ANA, request("original", "println(1);")).id();
    }

    private void assertOriginalIsIntact(UUID id) {
        SnippetDetail detail = service.get(ANA, id);
        assertThat(detail.name()).isEqualTo("original");
        assertThat(detail.content()).isEqualTo("println(1);");
    }

    @Test
    void noDatabaseConnectionIsHeldWhileCallingOtherServices() {
        for (RuleKind kind : RuleKind.values()) {
            rules.save(ANA, "printscript", kind, List.of(new Rule("regla", true, null)));
            rules.get(ANA, "printscript", kind);
        }
        UUID id = createOriginal();
        service.get(ANA, id);
        service.update(ANA, id, request("nuevo", "println(2);"));
        service.download(ANA, id, true);
        service.share(ANA, id, "auth0|beto");
        UUID testId = tests.create(ANA, id, new TestCaseRequest("t", null, null)).id();
        tests.list(ANA, id);
        tests.update(ANA, id, testId, new TestCaseRequest("t2", null, null));
        tests.run(ANA, id, testId);
        tests.delete(ANA, id, testId);
        service.delete(ANA, id);

        assertThat(connectionsDuringCalls).hasSizeGreaterThan(30).containsOnly(0);
    }

    @Test
    void roleIsAskedOnlyOnce() {
        UUID id = createOriginal();
        service.get(ANA, id);
        verify(permissions).roleOf(ANA, id);
    }

    @Test
    void createWithoutPermissionSavesNothingAndCleansUp() {
        doThrow(DOWN).when(permissions).grant(anyString(), any(), any());

        assertThatThrownBy(this::createOriginal).isSameAs(DOWN);
        assertThat(repository.count()).isZero();
        assertThat(files).isEmpty();
        verify(permissions).deleteBySnippet(any());
    }

    @Test
    void failedCleanUpDoesNotHideTheOriginalError() {
        doThrow(DOWN).when(permissions).grant(anyString(), any(), any());
        doThrow(new IllegalStateException("tampoco se pudo limpiar"))
                .when(permissions)
                .deleteBySnippet(any());

        assertThatThrownBy(this::createOriginal).isSameAs(DOWN);
        assertThat(files).isEmpty();
    }

    // La base pudo haber confirmado sin que nos enteráramos: borrar el código rompería el snippet.
    @Test
    void createDoesNotCleanUpWhenTheDatabaseFails() {
        doThrow(new DataAccessResourceFailureException("se cortó la conexión"))
                .when(repository)
                .save(any(Snippet.class));

        assertThatThrownBy(this::createOriginal)
                .isInstanceOf(DataAccessResourceFailureException.class);
        assertThat(files).hasSize(1);
        verify(permissions, never()).deleteBySnippet(any());
    }

    @Test
    void updateReplacesTheFile() {
        UUID id = createOriginal();
        service.update(ANA, id, request("nuevo", "println(2);"));

        assertThat(files.values()).containsExactly("println(2);");
        SnippetDetail detail = service.get(ANA, id);
        assertThat(detail.name()).isEqualTo("nuevo");
        assertThat(detail.content()).isEqualTo("println(2);");
    }

    private void markAsFormatted(UUID id) {
        UUID formatted = UUID.randomUUID();
        files.put(formatted, "formateado");
        Snippet snippet = repository.findById(id).orElseThrow();
        snippet.finishFormat(formatted);
        repository.save(snippet);
    }

    @Test
    void theFormattedFileIsDownloadedWithoutFormattingAgain() {
        UUID id = createOriginal();
        markAsFormatted(id);

        assertThat(service.download(ANA, id, true).content()).isEqualTo("formateado");
        assertThat(service.download(ANA, id, false).content()).isEqualTo("println(1);");
        verify(language, never()).format(anyString(), anyString(), any());
    }

    // El archivo formateado es del código anterior: no se puede descargar como si fuera del nuevo.
    @Test
    void afterAnUpdateTheOldFormattedFileIsNotUsed() {
        UUID id = createOriginal();
        markAsFormatted(id);
        service.update(ANA, id, request("nuevo", "println(2);"));

        service.download(ANA, id, true);
        verify(language).format("println(2);", "1.1", List.of());
    }

    @Test
    void deleteAlsoRemovesTheFormattedFile() {
        UUID id = createOriginal();
        markAsFormatted(id);
        service.delete(ANA, id);
        assertThat(files).isEmpty();
    }

    @Test
    void updateThatCannotSaveTheFileKeepsTheOriginal() {
        UUID id = createOriginal();
        doThrow(DOWN).when(assets).put(any(), anyString());

        assertThatThrownBy(() -> service.update(ANA, id, request("nuevo", "println(2);")))
                .isSameAs(DOWN);
        assertOriginalIsIntact(id);
    }

    // El caso que antes dejaba el código nuevo con los datos viejos.
    @Test
    void updateThatCannotConfirmKeepsTheOriginal() {
        UUID id = createOriginal();
        String tooLong = "x".repeat(300);

        assertThatThrownBy(() -> service.update(ANA, id, request(tooLong, "println(2);")))
                .isInstanceOf(RuntimeException.class);
        assertOriginalIsIntact(id);
    }

    @Test
    void deleteWorksEvenIfTheOtherServicesAreDown() {
        UUID id = createOriginal();
        tests.create(ANA, id, new TestCaseRequest("t", null, null));
        doThrow(DOWN).when(permissions).deleteBySnippet(any());
        doThrow(DOWN).when(assets).delete(any());

        service.delete(ANA, id);

        assertThat(repository.count()).isZero();
        assertThat(testCases.count()).isZero();
        assertThatThrownBy(() -> service.get(ANA, id)).isInstanceOf(SnippetNotFoundException.class);
    }

    @Test
    void shareGivesPermissionOnlyIfEverythingElseWorked() {
        UUID id = createOriginal();
        doThrow(DOWN).when(assets).get(any());

        assertThatThrownBy(() -> service.share(ANA, id, "auth0|beto")).isSameAs(DOWN);
        verify(permissions, never()).grant("auth0|beto", id, Role.READ);
    }

    // Alguien lo corre a mano y en el medio editan el snippet: ese resultado es del código viejo.
    // Si
    // se guardara, además, el test automático nunca correría.
    @Test
    void resultOfATestWhoseSnippetChangedWhileRunningIsNotSaved() {
        UUID id = createOriginal();
        UUID testId = tests.create(ANA, id, new TestCaseRequest("t", null, null)).id();
        doAnswer(
                        i -> {
                            service.update(ANA, id, request("nuevo", "println(2);"));
                            return new TestRunResult(true, List.of(), null);
                        })
                .when(language)
                .runTest(anyString(), anyString(), any(), any());

        assertThat(tests.run(ANA, id, testId).passed()).isTrue();
        assertThat(tests.list(ANA, id).getFirst().lastStatus()).isEqualTo(TestStatus.PENDING);
    }

    @Test
    void resultOfATestDeletedWhileRunningIsDiscarded() {
        UUID id = createOriginal();
        UUID testId = tests.create(ANA, id, new TestCaseRequest("t", null, null)).id();
        doAnswer(
                        i -> {
                            testCases.deleteById(testId);
                            return new TestRunResult(true, List.of(), null);
                        })
                .when(language)
                .runTest(anyString(), anyString(), any(), any());

        assertThat(tests.run(ANA, id, testId).passed()).isTrue();
        assertThat(testCases.count()).isZero();
    }
}
