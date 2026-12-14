package ar.edu.austral.grupo10.snippet.jobs;

import ar.edu.austral.grupo10.snippet.model.Rule;
import java.util.List;
import java.util.UUID;

// El pedido de lint o de formato, como lo define contracts.md.
public record RulesRequest(
        UUID snippetId, int revision, String content, String version, List<Rule> rules) {}
