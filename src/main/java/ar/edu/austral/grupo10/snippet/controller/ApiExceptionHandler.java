package ar.edu.austral.grupo10.snippet.controller;

import ar.edu.austral.grupo10.snippet.client.Diagnostic;
import ar.edu.austral.grupo10.snippet.client.InvalidCodeException;
import ar.edu.austral.grupo10.snippet.client.LanguageRequestException;
import ar.edu.austral.grupo10.snippet.client.ServiceUnavailableException;
import ar.edu.austral.grupo10.snippet.service.BadRequestException;
import ar.edu.austral.grupo10.snippet.service.NotOwnerException;
import ar.edu.austral.grupo10.snippet.service.SnippetNotFoundException;
import ar.edu.austral.grupo10.snippet.service.TestCaseNotFoundException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

// Traduce las excepciones a códigos HTTP. Todos los errores tienen el formato de contracts.md:
// { message }, salvo el código inválido, que es { errors }.
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler({SnippetNotFoundException.class, TestCaseNotFoundException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> notFound(RuntimeException e) {
        return message(e.getMessage());
    }

    @ExceptionHandler(NotOwnerException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public Map<String, String> notOwner(NotOwnerException e) {
        return message(e.getMessage());
    }

    @ExceptionHandler(InvalidCodeException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
    public Map<String, List<Diagnostic>> invalid(InvalidCodeException e) {
        return Map.of("errors", e.getErrors());
    }

    @ExceptionHandler({BadRequestException.class, LanguageRequestException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> badRequest(RuntimeException e) {
        return message(e.getMessage());
    }

    // La causa va al log y no a la respuesta: son detalles internos.
    @ExceptionHandler(ServiceUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public Map<String, String> unavailable(ServiceUnavailableException e) {
        logger.error(e.getMessage(), e);
        return message(e.getMessage());
    }

    // Cualquier otra cosa es un error nuestro.
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Map<String, String> unexpected(Exception e) {
        logger.error("Error inesperado", e);
        return message("Error interno");
    }

    // Un campo que no cumple lo que pide su DTO (@NotBlank, @Size...).
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        String fields =
                e.getFieldErrors().stream()
                        .map(error -> error.getField() + ": " + error.getDefaultMessage())
                        .sorted()
                        .collect(Collectors.joining("; "));
        return ResponseEntity.status(status).headers(headers).body(message(fields));
    }

    // El resto de lo que rechaza Spring antes de llegar al controller: JSON roto, un id que no es
    // un
    // UUID, una ruta que no existe, etc.
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        String text =
                status.isSameCodeAs(HttpStatus.BAD_REQUEST)
                        ? "El pedido está mal armado"
                        : "No se puede procesar el pedido";
        return ResponseEntity.status(status).headers(headers).body(message(text));
    }

    private static Map<String, String> message(String text) {
        return Map.of("message", text);
    }
}
