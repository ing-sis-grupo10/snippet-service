package ar.edu.austral.grupo10.snippet.client;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

// Guarda el código en el asset-service de la cátedra. Un contenido nunca se pisa: cada versión del
// código tiene su propio contentId, y el snippet dice cuál es el vigente.
@Component
public class AssetClient {

    private static final String SERVICE = "archivos";
    private static final String CONTAINER = "snippets";

    private final RestClient client;

    public AssetClient(RestClient.Builder builder, @Value("${services.asset.url}") String url) {
        this.client = builder.baseUrl(url).build();
    }

    public void put(UUID contentId, String content) {
        ServiceCall.call(
                SERVICE,
                () ->
                        client.put()
                                .uri("/{container}/{key}", CONTAINER, contentId)
                                .contentType(MediaType.TEXT_PLAIN)
                                .body(content)
                                .retrieve()
                                .toBodilessEntity());
    }

    public String get(UUID contentId) {
        return ServiceCall.call(
                SERVICE,
                () -> {
                    try {
                        return client.get()
                                .uri("/{container}/{key}", CONTAINER, contentId)
                                .retrieve()
                                .body(String.class);
                    } catch (HttpClientErrorException.NotFound e) {
                        throw new ContentNotFoundException(SERVICE, e);
                    }
                });
    }

    public void delete(UUID contentId) {
        ServiceCall.call(
                SERVICE,
                () ->
                        client.delete()
                                .uri("/{container}/{key}", CONTAINER, contentId)
                                .retrieve()
                                .toBodilessEntity());
    }
}
