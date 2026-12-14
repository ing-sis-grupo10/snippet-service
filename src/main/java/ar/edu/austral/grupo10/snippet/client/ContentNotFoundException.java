package ar.edu.austral.grupo10.snippet.client;

// asset-service responde, pero ese archivo no está: reintentar no lo va a hacer aparecer.
public class ContentNotFoundException extends ServiceUnavailableException {

    public ContentNotFoundException(String service, Throwable cause) {
        super(service, cause);
    }
}
