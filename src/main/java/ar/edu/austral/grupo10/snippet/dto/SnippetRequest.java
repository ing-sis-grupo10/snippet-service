package ar.edu.austral.grupo10.snippet.dto;

// Sirve para crear y para actualizar: al actualizar, el lenguaje es opcional.
public record SnippetRequest(
        String name, String description, String language, String version, String content) {}
