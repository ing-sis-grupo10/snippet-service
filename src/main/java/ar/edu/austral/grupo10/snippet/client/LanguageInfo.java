package ar.edu.austral.grupo10.snippet.client;

import java.util.List;

// Lo que cada lenguaje dice de sí mismo en /info. extension es la de sus archivos, sin punto; es
// null si no tiene.
public record LanguageInfo(
        String language, List<String> versions, String defaultVersion, String extension) {}
