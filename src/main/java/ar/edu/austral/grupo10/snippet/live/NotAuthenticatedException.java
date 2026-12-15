package ar.edu.austral.grupo10.snippet.live;

class NotAuthenticatedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    NotAuthenticatedException(Throwable cause) {
        super("La sesión no es válida. Volvé a iniciar sesión.", cause);
    }
}
