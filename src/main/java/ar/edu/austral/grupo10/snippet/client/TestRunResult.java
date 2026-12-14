package ar.edu.austral.grupo10.snippet.client;

import java.util.List;

// Lo que responde el servicio del lenguaje a /test.
public record TestRunResult(boolean passed, List<String> outputs, String error) {}
