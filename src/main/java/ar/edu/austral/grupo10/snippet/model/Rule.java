package ar.edu.austral.grupo10.snippet.model;

// Una regla como la eligió el usuario. Qué significa lo sabe solo el lenguaje: acá se guarda y se
// reenvía. value es el valor JSON tal cual: null, true, 2, "camel_case"...
public record Rule(String name, boolean enabled, Object value) {}
