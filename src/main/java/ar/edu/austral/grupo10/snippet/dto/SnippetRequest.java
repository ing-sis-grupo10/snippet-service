package ar.edu.austral.grupo10.snippet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Sirve para crear y para actualizar: al actualizar, el lenguaje es opcional. Que el lenguaje y la
// versión existan lo decide el servicio del lenguaje.
public record SnippetRequest(
        @NotBlank @Size(max = 255) String name,
        @Size(max = 1000) String description,
        String language,
        @NotBlank String version,
        @NotBlank String content) {}
