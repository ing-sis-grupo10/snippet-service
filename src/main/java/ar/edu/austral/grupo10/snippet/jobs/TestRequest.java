package ar.edu.austral.grupo10.snippet.jobs;

import java.util.List;
import java.util.UUID;

// El pedido de correr un test, como lo define contracts.md.
public record TestRequest(
        UUID snippetId,
        UUID testId,
        int revision,
        String content,
        String version,
        List<String> inputs,
        List<String> expectedOutputs) {}
