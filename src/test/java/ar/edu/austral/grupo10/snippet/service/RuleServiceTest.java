package ar.edu.austral.grupo10.snippet.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.LanguageClient;
import ar.edu.austral.grupo10.snippet.client.LanguageInfo;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.Role;
import ar.edu.austral.grupo10.snippet.client.RuleDefinition;
import ar.edu.austral.grupo10.snippet.dto.SnippetRequest;
import ar.edu.austral.grupo10.snippet.model.Rule;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import ar.edu.austral.grupo10.snippet.repository.UserRulesRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

// Con qué reglas se le pide al lenguaje que procese cada snippet. Lo que responde la API está en
// cases/rules.
@SpringBootTest(properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
class RuleServiceTest {

    private static final String ANA = "auth0|ana";
    private static final String BETO = "auth0|beto";
    private static final String CODE = "println(1);";
    private static final Rule NAMING = new Rule("naming", true, "snake");
    private static final Rule READ_INPUT = new Rule("read_input", false, null);

    @Autowired private RuleService rules;
    @Autowired private SnippetService service;
    @Autowired private SnippetRepository snippets;
    @Autowired private TransactionTemplate transaction;

    @Autowired private UserRulesRepository repository;
    @MockitoBean private AssetClient assets;
    @MockitoBean private PermissionClient permissions;
    @MockitoBean private Languages languages;

    private final LanguageClient language = mock(LanguageClient.class);

    @BeforeEach
    void setUp() {
        snippets.deleteAll();
        repository.deleteAll();
        when(languages.get("printscript")).thenReturn(language);
        when(language.language()).thenReturn("printscript");
        when(language.info())
                .thenReturn(new LanguageInfo("printscript", List.of("1.0", "1.1"), "1.1", "ps"));
        // Como en PrintScript: la regla de readInput no existe en 1.0.
        when(language.rules(any(), anyString())).thenReturn(catalog("naming", "read_input"));
        when(language.rules(RuleKind.LINT, "1.0")).thenReturn(catalog("naming"));
        when(permissions.roleOf(anyString(), any())).thenReturn(Optional.of(Role.READ));
        when(assets.get(any())).thenReturn(CODE);
    }

    private static List<RuleDefinition> catalog(String... names) {
        return Stream.of(names)
                .map(name -> new RuleDefinition(name, "", "flag", List.of(), true, null))
                .toList();
    }

    private UUID create(String userId, String version) {
        var request = new SnippetRequest("Hola", "", "printscript", version, CODE);
        return service.create(userId, request).id();
    }

    @Test
    void snippetsAreLintedWithTheRulesOfTheirOwner() {
        rules.save(ANA, "printscript", RuleKind.LINT, List.of(NAMING, READ_INPUT));

        create(ANA, "1.1");
        verify(language).lint(CODE, "1.1", List.of(NAMING, READ_INPUT));
        create(BETO, "1.1");
        verify(language).lint(CODE, "1.1", List.of());
    }

    @Test
    void rulesThatTheVersionDoesNotHaveAreNotSent() {
        rules.save(ANA, "printscript", RuleKind.LINT, List.of(NAMING, READ_INPUT));

        create(ANA, "1.0");
        verify(language).lint(CODE, "1.0", List.of(NAMING));
    }

    @Test
    void aSharedSnippetIsFormattedWithTheRulesOfItsOwner() {
        rules.save(ANA, "printscript", RuleKind.FORMAT, List.of(NAMING));
        rules.save(BETO, "printscript", RuleKind.FORMAT, List.of(READ_INPUT));
        UUID id = create(ANA, "1.1");

        service.download(BETO, id, true);
        verify(language).format(CODE, "1.1", List.of(NAMING));
    }

    @Test
    void savingTwiceAtOnceDoesNotFail() {
        UserRulesRepository busy = mock(UserRulesRepository.class);
        when(busy.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("clave repetida"))
                .thenReturn(null);

        new RuleService(busy, snippets, transaction, languages)
                .save(ANA, "printscript", RuleKind.LINT, List.of(NAMING));
        verify(busy, times(2)).saveAndFlush(any());
    }
}
