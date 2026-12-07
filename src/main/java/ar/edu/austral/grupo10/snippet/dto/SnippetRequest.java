package ar.edu.austral.grupo10.snippet.dto;

// Sirve para crear y para actualizar: en el update se ignora el lenguaje.
public record SnippetRequest(
        String name, String description, String language, String version, String content) {}
