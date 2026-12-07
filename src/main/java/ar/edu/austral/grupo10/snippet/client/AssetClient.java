package ar.edu.austral.grupo10.snippet.client;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

// Guarda el contenido de los snippets en el asset-service de la cátedra.
@Component
public class AssetClient {

    private static final String CONTAINER = "snippets";

    private final RestClient client;

    public AssetClient(RestClient.Builder builder, @Value("${services.asset.url}") String url) {
        this.client = builder.baseUrl(url).build();
    }

    public void put(UUID snippetId, String content) {
        client.put()
                .uri("/{container}/{key}", CONTAINER, snippetId)
                .contentType(MediaType.TEXT_PLAIN)
                .body(content)
                .retrieve()
                .toBodilessEntity();
    }

    public String get(UUID snippetId) {
        return client.get()
                .uri("/{container}/{key}", CONTAINER, snippetId)
                .retrieve()
                .body(String.class);
    }

    public void delete(UUID snippetId) {
        client.delete()
                .uri("/{container}/{key}", CONTAINER, snippetId)
                .retrieve()
                .toBodilessEntity();
    }
}
