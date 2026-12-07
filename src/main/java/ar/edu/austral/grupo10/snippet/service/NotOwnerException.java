package ar.edu.austral.grupo10.snippet.service;

public class NotOwnerException extends RuntimeException {

    public NotOwnerException() {
        super("Solo el owner puede modificar o borrar el snippet");
    }
}
