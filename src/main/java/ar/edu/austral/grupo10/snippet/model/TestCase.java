package ar.edu.austral.grupo10.snippet.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// Un caso de prueba de un snippet: qué se le ingresa y qué tiene que imprimir.
@Entity
@Table(name = "snippet_test")
public class TestCase {

    @Id @GeneratedValue private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "snippet_id")
    private Snippet snippet;

    @Column(nullable = false)
    private String name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private List<String> inputs;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "expected_outputs", nullable = false)
    private List<String> expectedOutputs;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_status", nullable = false)
    private TestStatus lastStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "last_outputs")
    private List<String> lastOutputs;

    @Column(name = "last_error", columnDefinition = "text")
    private String lastError;

    @Column(name = "last_run_at")
    private Instant lastRunAt;

    // Sube cada vez que cambia lo que hay que correr: el test o el snippet. Así se descartan los
    // resultados que ya no corresponden.
    @Column(name = "run_revision", nullable = false)
    private int runRevision;

    // Cuándo se envió a la cola; null si falta enviarlo. Solo importa si está PENDING.
    @Column(name = "sent_at")
    private Instant sentAt;

    protected TestCase() {}

    public TestCase(
            Snippet snippet, String name, List<String> inputs, List<String> expectedOutputs) {
        this.snippet = snippet;
        update(name, inputs, expectedOutputs);
    }

    // Si el test cambia, el resultado anterior deja de valer.
    public final void update(String name, List<String> inputs, List<String> expectedOutputs) {
        this.name = name;
        this.inputs = inputs;
        this.expectedOutputs = expectedOutputs;
        this.lastStatus = TestStatus.NOT_RUN;
        this.runRevision++;
        this.lastOutputs = null;
        this.lastError = null;
        this.lastRunAt = null;
    }

    public boolean isRunPending(int revision) {
        return lastStatus == TestStatus.PENDING && runRevision == revision;
    }

    public int getRunRevision() {
        return runRevision;
    }

    public UUID getId() {
        return id;
    }

    public Snippet getSnippet() {
        return snippet;
    }

    public String getName() {
        return name;
    }

    public List<String> getInputs() {
        return inputs;
    }

    public List<String> getExpectedOutputs() {
        return expectedOutputs;
    }

    public TestStatus getLastStatus() {
        return lastStatus;
    }

    // ERROR: no se pudo ejecutar. FAILED: se ejecutó pero imprimió otra cosa.
    public void recordRun(boolean passed, List<String> outputs, String error) {
        if (error != null) {
            this.lastStatus = TestStatus.ERROR;
        } else {
            this.lastStatus = passed ? TestStatus.PASSED : TestStatus.FAILED;
        }
        this.lastOutputs = outputs;
        this.lastError = error;
        this.lastRunAt = Instant.now();
    }

    public List<String> getLastOutputs() {
        return lastOutputs;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getLastRunAt() {
        return lastRunAt;
    }
}
