package ar.edu.austral.grupo10.snippet.client;

import java.util.ArrayList;
import java.util.List;

// El lenguaje rechazó el código: trae cada error con su posición.
public class InvalidCodeException extends RuntimeException {

    // ArrayList y no List: las excepciones son serializables y SpotBugs exige que sus campos
    // también lo sean.
    private final ArrayList<Diagnostic> errors;

    public InvalidCodeException(List<Diagnostic> errors) {
        super("El código no es válido");
        this.errors = new ArrayList<>(errors);
    }

    public List<Diagnostic> getErrors() {
        return List.copyOf(errors);
    }
}
