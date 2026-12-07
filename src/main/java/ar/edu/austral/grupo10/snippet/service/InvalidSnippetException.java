package ar.edu.austral.grupo10.snippet.service;

import ar.edu.austral.grupo10.snippet.client.Diagnostic;
import java.util.ArrayList;
import java.util.List;

public class InvalidSnippetException extends RuntimeException {

    // ArrayList y no List: las excepciones son serializables y SpotBugs exige que sus campos
    // también lo sean.
    private final ArrayList<Diagnostic> errors;

    public InvalidSnippetException(List<Diagnostic> errors) {
        super("El snippet no es válido");
        this.errors = new ArrayList<>(errors);
    }

    public List<Diagnostic> getErrors() {
        return List.copyOf(errors);
    }
}
