package ar.edu.austral.grupo10.snippet.service;

import java.util.UUID;

// También se usa cuando el usuario no tiene permiso: así no se revela que el snippet existe.
public class SnippetNotFoundException extends RuntimeException {

    public SnippetNotFoundException(UUID id) {
        super("No se encontró el snippet " + id);
    }
}
