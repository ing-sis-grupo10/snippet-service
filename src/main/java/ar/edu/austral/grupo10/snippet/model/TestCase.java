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
}
