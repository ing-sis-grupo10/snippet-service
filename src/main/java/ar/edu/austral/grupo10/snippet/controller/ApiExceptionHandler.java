package ar.edu.austral.grupo10.snippet.controller;

import ar.edu.austral.grupo10.snippet.client.Diagnostic;
import ar.edu.austral.grupo10.snippet.service.InvalidSnippetException;
import ar.edu.austral.grupo10.snippet.service.NotOwnerException;
import ar.edu.austral.grupo10.snippet.service.SnippetNotFoundException;
import ar.edu.austral.grupo10.snippet.service.TestCaseNotFoundException;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// Traduce las excepciones del service a códigos HTTP.
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(SnippetNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> notFound(SnippetNotFoundException e) {
        return Map.of("message", e.getMessage());
    }

    @ExceptionHandler(NotOwnerException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public Map<String, String> notOwner(NotOwnerException e) {
        return Map.of("message", e.getMessage());
    }

    @ExceptionHandler(InvalidSnippetException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
    public Map<String, List<Diagnostic>> invalid(InvalidSnippetException e) {
        return Map.of("errors", e.getErrors());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> badRequest(IllegalArgumentException e) {
        return Map.of("message", e.getMessage());
    }

    @ExceptionHandler(TestCaseNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> testNotFound(TestCaseNotFoundException e) {
        return Map.of("message", e.getMessage());
    }
}
