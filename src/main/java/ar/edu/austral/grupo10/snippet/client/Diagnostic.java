package ar.edu.austral.grupo10.snippet.client;

import java.io.Serializable;

// Un error o un issue con su posición, tal como lo devuelve printscript-service.
// Serializable porque viaja dentro de InvalidSnippetException (las excepciones lo son).
public record Diagnostic(String message, int line, int column) implements Serializable {}
