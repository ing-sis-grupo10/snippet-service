package ar.edu.austral.grupo10.snippet.dto;

import ar.edu.austral.grupo10.snippet.model.LintViolation;

public record ViolationResponse(String rule, String message, int line, int column) {

    public static ViolationResponse from(LintViolation violation) {
        return new ViolationResponse(
                violation.getRule(),
                violation.getMessage(),
                violation.getLine(),
                violation.getColumn());
    }
}
