package ar.edu.austral.grupo10.snippet.dto;

// Lo que se descarga de un snippet: el nombre del archivo y su código.
public record SnippetFile(String name, String content) {}
