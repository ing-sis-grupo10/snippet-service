package ar.edu.austral.grupo10.snippet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

// Sirve para crear y para actualizar un test. Sin inputs o sin outputs esperados es una lista
// vacía.
public record TestCaseRequest(
        @NotBlank @Size(max = 255) String name,
        List<@NotNull String> inputs,
        List<@NotNull String> expectedOutputs) {

    public TestCaseRequest {
        inputs = inputs == null ? List.of() : inputs;
        expectedOutputs = expectedOutputs == null ? List.of() : expectedOutputs;
    }
}
