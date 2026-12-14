package ar.edu.austral.grupo10.snippet.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import ar.edu.austral.grupo10.snippet.model.LintViolation;
import ar.edu.austral.grupo10.snippet.model.Rule;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.model.TestCase;
import ar.edu.austral.grupo10.snippet.model.TestStatus;
import ar.edu.austral.grupo10.snippet.model.UserRules;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

// Corre las migraciones en un PostgreSQL como el de producción. Con "validate", si a una entidad le
// falta su columna la aplicación no arranca y el test falla. Necesita Docker: en el CI corre
// siempre
// y en local se saltea si está apagado.
@SpringBootTest(
        properties = {
            "AUTH0_DOMAIN=test.example.com",
            "AUTH0_AUDIENCE=https://test-api",
            "spring.flyway.enabled=true",
            "spring.jpa.hibernate.ddl-auto=validate"
        })
@Testcontainers(disabledWithoutDocker = true)
class MigrationsTest {

    @Container @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16");

    @Autowired private SnippetRepository snippets;
    @Autowired private TestCaseRepository testCases;
    @Autowired private UserRulesRepository userRules;

    @Test
    void everythingIsSavedAndReadBack() {
        Snippet snippet =
                new Snippet(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "auth0|ana",
                        "Hola",
                        null,
                        "printscript",
                        "1.1");
        snippet.finishLint(
                List.of(
                        new LintViolation(null, "error de sintaxis", 2, 1),
                        new LintViolation("regla", "m".repeat(2000), 1, 9),
                        new LintViolation("regla", "primera", 1, 5)));
        snippets.save(snippet);
        TestCase testCase = new TestCase(snippet, "Saluda", List.of("Juan"), List.of("Hola Juan"));
        testCase.recordRun(false, List.of("Chau"), null);
        testCases.save(testCase);

        Snippet saved = snippets.findById(snippet.getId()).orElseThrow();
        assertThat(saved.getContentId()).isEqualTo(snippet.getContentId());
        assertThat(saved.getViolations())
                .extracting(LintViolation::getLine, LintViolation::getColumn)
                .containsExactly(tuple(1, 5), tuple(1, 9), tuple(2, 1));

        TestCase savedTest = testCases.findBySnippetIdOrderByName(snippet.getId()).get(0);
        assertThat(savedTest.getInputs()).containsExactly("Juan");
        assertThat(savedTest.getLastOutputs()).containsExactly("Chau");
        assertThat(savedTest.getLastStatus()).isEqualTo(TestStatus.FAILED);
    }

    // Cada valor vuelve con su tipo: el lenguaje rechaza un "2" donde va un 2.
    @Test
    void rulesAreReplacedAndKeepTheTypeOfTheirValue() {
        var id = new UserRules.Id("auth0|ana", "printscript", RuleKind.FORMAT);
        List<Rule> rules =
                List.of(
                        new Rule("flag", false, null),
                        new Rule("boolean", true, false),
                        new Rule("number", true, 2),
                        new Rule("enum", true, "camel_case"));
        userRules.save(new UserRules(id, List.of()));
        userRules.save(new UserRules(id, rules));

        assertThat(userRules.findById(id).orElseThrow().getRules()).isEqualTo(rules);
    }
}
