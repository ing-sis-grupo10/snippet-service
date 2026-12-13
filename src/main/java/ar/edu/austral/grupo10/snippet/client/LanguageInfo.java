package ar.edu.austral.grupo10.snippet.client;

import java.util.List;

// Lo que cada lenguaje dice de sí mismo en /info.
public record LanguageInfo(String language, List<String> versions, String defaultVersion) {}
