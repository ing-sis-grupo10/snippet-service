package ar.edu.austral.grupo10.snippet.client;

import java.io.Serializable;

// Un problema del código con su posición, tal como lo devuelve el servicio del lenguaje. rule es la
// regla de linteo que no se cumple, o null si es un error de sintaxis.
// Serializable porque viaja dentro de InvalidCodeException (las excepciones lo son).
public record Diagnostic(String rule, String message, int line, int column)
        implements Serializable {}
