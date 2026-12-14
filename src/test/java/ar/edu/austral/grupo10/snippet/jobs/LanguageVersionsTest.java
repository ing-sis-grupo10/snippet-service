package ar.edu.austral.grupo10.snippet.jobs;

import static org.assertj.core.api.Assertions.assertThat;

import ar.edu.austral.grupo10.snippet.model.FormatStatus;
import ar.edu.austral.grupo10.snippet.model.LintStatus;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import ar.edu.austral.grupo10.snippet.repository.LanguageVersionRepository;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

// #17. Cada test arranca con dos snippets de PrintScript, de distintos usuarios, y uno de Python,
// todos válidos y revalidados con la versión 1 de su lenguaje.
@SpringBootTest(properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
class LanguageVersionsTest {

    @Autowired private LanguageVersions versions;
    @Autowired private LanguageVersionRepository repository;
    @Autowired private SnippetRepository snippets;

    private Snippet ofAna;
    private Snippet ofBeto;
    private Snippet inPython;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        snippets.deleteAll();
        announce("printscript", "1");
        announce("python", "1");
        settle();
        ofAna = valid("auth0|ana", "printscript");
        ofBeto = valid("auth0|beto", "printscript");
        inPython = valid("auth0|ana", "python");
    }

    private Snippet valid(String owner, String language) {
        Snippet snippet =
                new Snippet(
                        UUID.randomUUID(), UUID.randomUUID(), owner, "Hola", "", language, "1.1");
        snippet.finishLint(List.of());
        snippet.finishFormat(UUID.randomUUID());
        return snippets.save(snippet);
    }

    private void announce(String language, String version) {
        versions.register(new VersionAnnouncement(language, version));
    }

    // Como si hubiera pasado el tiempo de espera desde el último aviso.
    private void settle() {
        versions.revalidate(Instant.now().plusSeconds(1));
    }

    private Snippet reload(Snippet snippet) {
        return snippets.findById(snippet.getId()).orElseThrow();
    }

    @Test
    void aNewVersionRevalidatesTheSnippetsOfEveryUserInThatLanguage() {
        announce("PrintScript", "2");
        settle();

        for (Snippet snippet : List.of(ofAna, ofBeto)) {
            assertThat(reload(snippet).isLintPending(1)).isTrue();
            assertThat(reload(snippet).getFormatStatus()).isEqualTo(FormatStatus.DONE);
        }
        assertThat(reload(inPython).getLintStatus()).isEqualTo(LintStatus.VALID);
    }

    @Test
    void restartingOrAddingReplicasDoesNothing() {
        announce("printscript", "1");
        announce("printscript", "1");
        settle();

        assertThat(reload(ofAna).getLintStatus()).isEqualTo(LintStatus.VALID);
    }

    // Puede haber réplicas viejas procesando.
    @Test
    void itWaitsUntilTheDeployEnds() {
        announce("printscript", "2");
        versions.revalidate();

        assertThat(reload(ofAna).getLintStatus()).isEqualTo(LintStatus.VALID);
    }

    // Otra réplica se actualizó después: se cuenta de nuevo desde su aviso.
    @Test
    void anotherReplicaWithTheNewVersionRestartsTheWait() {
        announce("printscript", "2");
        Instant afterTheFirst = Instant.now().plusMillis(20);
        while (Instant.now().isBefore(afterTheFirst)) {
            Thread.onSpinWait();
        }
        announce("printscript", "2");

        versions.revalidate(afterTheFirst);
        assertThat(reload(ofAna).getLintStatus()).isEqualTo(LintStatus.VALID);
        settle();
        assertThat(reload(ofAna).getLintStatus()).isEqualTo(LintStatus.PENDING);
    }

    @Test
    void eachVersionRevalidatesOnce() {
        announce("printscript", "2");
        settle();
        settle();
        assertThat(reload(ofAna).getLintRevision()).isEqualTo(1);

        // Volver a la anterior también es un cambio.
        announce("printscript", "1");
        settle();
        assertThat(reload(ofAna).getLintRevision()).isEqualTo(2);
    }
}
