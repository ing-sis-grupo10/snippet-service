package ar.edu.austral.grupo10.snippet.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

// Un problema que encontró el linter. No es una entidad propia: vive dentro del snippet.
@Embeddable
public class LintViolation {

    // Vacía si es un error de sintaxis.
    private String rule;

    // Lo escribe cada lenguaje: no se sabe qué tan largo puede ser.
    @Column(nullable = false, columnDefinition = "text")
    private String message;

    // "line" y "column" son palabras reservadas de SQL.
    @Column(name = "line_number", nullable = false)
    private int line;

    @Column(name = "column_number", nullable = false)
    private int column;

    protected LintViolation() {}

    public LintViolation(String rule, String message, int line, int column) {
        this.rule = rule;
        this.message = message;
        this.line = line;
        this.column = column;
    }

    public String getRule() {
        return rule;
    }

    public String getMessage() {
        return message;
    }

    public int getLine() {
        return line;
    }

    public int getColumn() {
        return column;
    }
}
