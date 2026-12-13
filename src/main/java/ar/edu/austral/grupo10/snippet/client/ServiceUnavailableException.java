package ar.edu.austral.grupo10.snippet.client;

// Otro servicio no responde o responde algo inesperado. No es un error de quien hizo el pedido.
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String service, Throwable cause) {
        super("El servicio de " + service + " no está disponible", cause);
    }
}
