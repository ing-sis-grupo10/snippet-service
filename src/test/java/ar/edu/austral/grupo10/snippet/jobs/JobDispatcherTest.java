package ar.edu.austral.grupo10.snippet.jobs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.ContentNotFoundException;
import ar.edu.austral.grupo10.snippet.client.LanguageClient;
import ar.edu.austral.grupo10.snippet.client.LanguageInfo;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.Role;
import ar.edu.austral.grupo10.snippet.client.RuleDefinition;
import ar.edu.austral.grupo10.snippet.client.ServiceUnavailableException;
import ar.edu.austral.grupo10.snippet.dto.SnippetRequest;
import ar.edu.austral.grupo10.snippet.model.FormatStatus;
import ar.edu.austral.grupo10.snippet.model.LintStatus;
import ar.edu.austral.grupo10.snippet.model.Rule;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.model.TestCase;
import ar.edu.austral.grupo10.snippet.model.TestStatus;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import ar.edu.austral.grupo10.snippet.repository.TestCaseRepository;
import ar.edu.austral.grupo10.snippet.repository.UserRulesRepository;
import ar.edu.austral.grupo10.snippet.service.RuleService;
import ar.edu.austral.grupo10.snippet.service.SnippetService;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

// Qué se manda a la cola y qué pasa si algo falla. Acá no hay Redis: se mira qué se publicaría.
@SpringBootTest(properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
class JobDispatcherTest {

    private static final String ANA = "auth0|ana";
    private static final Rule NAMING = new Rule("naming", true, "snake");

    @Autowired private JobDispatcher dispatcher;
    @Autowired private RuleService rules;
    @Autowired private SnippetRepository snippets;
    @Autowired private UserRulesRepository userRules;
    @Autowired private TestCaseRepository testCases;
    @Autowired private SnippetService service;
    @Autowired private HikariDataSource dataSource;
    @Autowired private TransactionTemplate transaction;
    @MockitoBean private JobStreams streams;
    @MockitoBean private AssetClient assets;
    @MockitoBean private Languages languages;
    @MockitoBean private PermissionClient permissions;

    private final LanguageClient printScript = language("printscript");
    private final LanguageClient python = language("python");

    @BeforeEach
    void setUp() {
        testCases.deleteAll();
        snippets.deleteAll();
        userRules.deleteAll();
        when(languages.get("printscript")).thenReturn(printScript);
        when(languages.get("python")).thenReturn(python);
        when(assets.get(any())).thenReturn("codigo");
    }

    private static LanguageClient language(String name) {
        LanguageClient client = mock(LanguageClient.class);
        when(client.language()).thenReturn(name);
        when(client.info()).thenReturn(new LanguageInfo(name, List.of("1.1"), "1.1", "ps"));
        when(client.rules(any(), anyString()))
                .thenReturn(
                        List.of(
                                new RuleDefinition(
                                        "naming", "", "enum", List.of(), true, "camel")));
        return client;
    }

    // Ya linteado y formateado: no tiene nada pendiente.
    private Snippet ready(String ownerId, String language) {
        Snippet snippet =
                new Snippet(
                        UUID.randomUUID(), UUID.randomUUID(), ownerId, "Hola", "", language, "1.1");
        snippet.finishLint(List.of());
        snippet.finishFormat(UUID.randomUUID());
        return snippets.save(snippet);
    }

    private void changeRules(String language, RuleKind kind) {
        rules.save(ANA, language, kind, List.of(NAMING));
    }

    private Snippet reload(Snippet snippet) {
        return snippets.findById(snippet.getId()).orElseThrow();
    }

    private RulesRequest request(Snippet snippet, int revision) {
        return new RulesRequest(snippet.getId(), revision, "codigo", "1.1", List.of(NAMING));
    }

    @Test
    void aLintRuleOnlyAffectsTheLintOfTheSnippetsOfThatOwnerAndLanguage() {
        Snippet affected = ready(ANA, "printscript");
        Snippet otherLanguage = ready(ANA, "python");
        Snippet otherOwner = ready("auth0|beto", "printscript");

        changeRules("printscript", RuleKind.LINT);

        assertThat(reload(affected).getLintStatus()).isEqualTo(LintStatus.PENDING);
        assertThat(reload(affected).getFormatStatus()).isEqualTo(FormatStatus.DONE);
        assertThat(reload(otherLanguage).getLintStatus()).isEqualTo(LintStatus.VALID);
        assertThat(reload(otherOwner).getLintStatus()).isEqualTo(LintStatus.VALID);

        dispatcher.dispatch();
        verify(streams).publish("lint-requests.printscript", request(affected, 1));
        verify(streams).publish(anyString(), any());
    }

    @Test
    void aFormatRuleOnlyAffectsTheFormat() {
        Snippet snippet = ready(ANA, "printscript");

        changeRules("printscript", RuleKind.FORMAT);
        dispatcher.dispatch();

        assertThat(reload(snippet).getLintStatus()).isEqualTo(LintStatus.VALID);
        verify(streams).publish("format-requests.printscript", request(snippet, 1));
        verify(streams).publish(anyString(), any());
    }

    // #16
    @Test
    void editingASnippetSendsAllItsTests() {
        Snippet snippet = ready(ANA, "printscript");
        Snippet other = ready(ANA, "printscript");
        TestCase first = testCases.save(new TestCase(snippet, "a", List.of("1"), List.of("2")));
        TestCase second = testCases.save(new TestCase(snippet, "b", List.of(), List.of()));
        TestCase untouched = testCases.save(new TestCase(other, "c", List.of(), List.of()));
        when(permissions.roleOf(ANA, snippet.getId())).thenReturn(Optional.of(Role.OWNER));

        service.update(ANA, snippet.getId(), new SnippetRequest("Hola", "", null, "1.1", "nuevo"));
        dispatcher.dispatch();

        for (TestCase test : List.of(first, second)) {
            assertThat(testCases.findById(test.getId()).orElseThrow().getLastStatus())
                    .isEqualTo(TestStatus.PENDING);
            verify(streams)
                    .publish(
                            "test-requests.printscript",
                            new TestRequest(
                                    snippet.getId(),
                                    test.getId(),
                                    2,
                                    "codigo",
                                    "1.1",
                                    test.getInputs(),
                                    test.getExpectedOutputs()));
        }
        assertThat(testCases.findById(untouched.getId()).orElseThrow().getLastStatus())
                .isEqualTo(TestStatus.NOT_RUN);
        clearInvocations(streams);
        dispatcher.dispatch();
        verifyNoInteractions(streams);
    }

    @Test
    void ifTheFileIsMissingItsTestsEndWithAnError() {
        Snippet snippet = ready(ANA, "printscript");
        TestCase test = testCases.save(new TestCase(snippet, "a", List.of(), List.of()));
        transaction.executeWithoutResult(status -> testCases.startRuns(snippet.getId()));
        when(assets.get(any())).thenThrow(new ContentNotFoundException("archivos", null));

        dispatcher.dispatch();
        assertThat(testCases.findById(test.getId()).orElseThrow().getLastStatus())
                .isEqualTo(TestStatus.ERROR);
    }

    @Test
    void eachJobIsSentOnce() {
        ready(ANA, "printscript");
        changeRules("printscript", RuleKind.LINT);
        dispatcher.dispatch();
        clearInvocations(streams);

        dispatcher.dispatch();
        verifyNoInteractions(streams);
    }

    @Test
    void changingTheRulesAgainSendsANewRevision() {
        Snippet snippet = ready(ANA, "printscript");
        changeRules("printscript", RuleKind.LINT);
        dispatcher.dispatch();

        changeRules("printscript", RuleKind.LINT);
        dispatcher.dispatch();
        verify(streams).publish("lint-requests.printscript", request(snippet, 2));
    }

    @Test
    void aJobWithoutAnswerIsSentAgain() {
        Snippet snippet = ready(ANA, "printscript");
        changeRules("printscript", RuleKind.LINT);
        Instant longAgo =
                Instant.now().minus(JobDispatcher.RESEND_AFTER).minus(Duration.ofMinutes(1));
        snippets.markLintSent(snippet.getId(), 1, longAgo);

        dispatcher.dispatch();
        verify(streams).publish("lint-requests.printscript", request(snippet, 1));
    }

    @Test
    void ifTheQueueIsDownTheJobWaits() {
        Snippet snippet = ready(ANA, "printscript");
        changeRules("printscript", RuleKind.LINT);
        doThrow(new RedisConnectionFailureException("caído")).when(streams).publish(any(), any());
        assertThatThrownBy(dispatcher::dispatch)
                .isInstanceOf(RedisConnectionFailureException.class);

        doNothing().when(streams).publish(any(), any());
        clearInvocations(streams);
        dispatcher.dispatch();
        verify(streams).publish("lint-requests.printscript", request(snippet, 1));
    }

    @Test
    void aSnippetWithoutItsFileIsSkippedAndTheRestContinue() {
        Snippet broken = ready(ANA, "printscript");
        Snippet fine = ready(ANA, "printscript");
        when(assets.get(broken.getContentId()))
                .thenThrow(new ContentNotFoundException("archivos", null));
        changeRules("printscript", RuleKind.LINT);

        dispatcher.dispatch();
        assertThat(reload(broken).getLintStatus()).isEqualTo(LintStatus.FAILED);
        verify(streams).publish("lint-requests.printscript", request(fine, 1));
    }

    @Test
    void aLanguageThatIsDownDoesNotStopTheOthers() {
        Snippet waiting = ready(ANA, "printscript");
        Snippet fine = ready(ANA, "python");
        changeRules("printscript", RuleKind.LINT);
        changeRules("python", RuleKind.LINT);
        when(printScript.rules(any(), anyString()))
                .thenThrow(new ServiceUnavailableException("printscript", null));

        dispatcher.dispatch();
        verify(streams).publish("lint-requests.python", request(fine, 1));
        verify(streams, never()).publish(eq("lint-requests.printscript"), any());
        assertThat(reload(waiting).getLintStatus()).isEqualTo(LintStatus.PENDING);
    }

    @Test
    void noDatabaseConnectionIsHeldWhileCallingOtherServices() {
        ready(ANA, "printscript");
        changeRules("printscript", RuleKind.LINT);
        changeRules("printscript", RuleKind.FORMAT);
        doAnswer(
                        i -> {
                            assertThat(dataSource.getHikariPoolMXBean().getActiveConnections())
                                    .isZero();
                            return "codigo";
                        })
                .when(assets)
                .get(any());

        dispatcher.dispatch();
        verify(streams).publish(eq("lint-requests.printscript"), any());
        verify(streams).publish(eq("format-requests.printscript"), any());
    }
}
