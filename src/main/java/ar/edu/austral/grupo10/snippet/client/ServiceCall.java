package ar.edu.austral.grupo10.snippet.client;

import java.util.function.Supplier;
import org.springframework.web.client.RestClientException;

// Cualquier falla al hablar con otro servicio (no conecta, tarda demasiado, responde un error) se
// traduce igual en todos los clientes.
final class ServiceCall {

    private ServiceCall() {}

    static <T> T call(String service, Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientException e) {
            throw new ServiceUnavailableException(service, e);
        }
    }
}
