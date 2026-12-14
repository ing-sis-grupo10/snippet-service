package ar.edu.austral.grupo10.snippet.dto;

import ar.edu.austral.grupo10.snippet.model.Rule;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

// Si la regla existe y si el valor le corresponde lo controla el lenguaje.
public record RuleRequest(@NotBlank String name, @NotNull Boolean enabled, Object value) {

    public Rule toRule() {
        return new Rule(name, enabled, value);
    }
}
