package ar.edu.austral.grupo10.snippet.client;

import ar.edu.austral.grupo10.snippet.model.Rule;
import java.util.List;

// Una regla del catálogo de un lenguaje, con lo necesario para mostrarla: tipo, opciones y valor.
public record RuleDefinition(
        String name,
        String description,
        String type,
        List<String> options,
        boolean enabled,
        Object value) {

    // La misma regla como la dejó el usuario. Sin valor, queda el del catálogo.
    public RuleDefinition with(Rule chosen) {
        return new RuleDefinition(
                name,
                description,
                type,
                options,
                chosen.enabled(),
                chosen.value() == null ? value : chosen.value());
    }
}
