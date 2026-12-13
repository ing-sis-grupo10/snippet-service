package ar.edu.austral.grupo10.snippet.dto;

import jakarta.validation.constraints.NotBlank;

public record ShareRequest(@NotBlank String userId) {}
