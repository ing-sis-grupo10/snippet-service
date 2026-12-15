package ar.edu.austral.grupo10.snippet.service;

import java.util.List;
import java.util.UUID;

// Un test listo para correr. La revisión dice si el resultado todavía vale al guardarlo.
public record TestRun(
        UUID testId,
        int revision,
        String language,
        String version,
        String content,
        List<String> inputs,
        List<String> expectedOutputs) {}
