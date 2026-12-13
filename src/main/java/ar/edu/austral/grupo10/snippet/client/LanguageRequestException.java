package ar.edu.austral.grupo10.snippet.client;

// El pedido no se puede cumplir por cómo está armado: el lenguaje no existe o no tiene esa versión.
public class LanguageRequestException extends RuntimeException {

    public LanguageRequestException(String message) {
        super(message);
    }
}
