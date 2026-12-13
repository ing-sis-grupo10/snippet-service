package ar.edu.austral.grupo10.snippet.service;

// El pedido no se puede cumplir por algo que mandó el usuario. Su mensaje se le muestra tal cual.
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
