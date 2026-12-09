package ar.edu.austral.grupo10.snippet.client;

import ar.edu.austral.grupo10.snippet.dto.UserResponse;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class PermissionClient {

    private final RestClient client;

    public PermissionClient(
            RestClient.Builder builder, @Value("${services.permission.url}") String url) {
        this.client = builder.baseUrl(url).build();
    }

    public void grant(String userId, UUID snippetId, Role role) {
        client.post()
                .uri("/permissions")
                .body(Map.of("userId", userId, "snippetId", snippetId, "role", role))
                .retrieve()
                .toBodilessEntity();
    }

    // Vacío si el usuario no tiene ningún permiso sobre el snippet (permission-service da 404).
    public Optional<Role> roleOf(String userId, UUID snippetId) {
        return client.get()
                .uri(
                        uri ->
                                uri.path("/permissions/check")
                                        .queryParam("userId", userId)
                                        .queryParam("snippetId", snippetId)
                                        .build())
                .exchange(
                        (request, response) -> {
                            if (response.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
                                return Optional.<Role>empty();
                            }
                            return Optional.of(response.bodyTo(RoleResponse.class).role());
                        });
    }

    public List<UUID> snippetIds(String userId, Relation relation) {
        UUID[] ids =
                client.get()
                        .uri(
                                uri ->
                                        uri.path("/permissions/snippets")
                                                .queryParam("userId", userId)
                                                .queryParam("relation", relation)
                                                .build())
                        .retrieve()
                        .body(UUID[].class);
        return ids == null ? List.of() : List.of(ids);
    }

    public void deleteBySnippet(UUID snippetId) {
        client.delete().uri("/permissions/snippets/{id}", snippetId).retrieve().toBodilessEntity();
    }

    public List<UserResponse> searchUsers(String search) {
        UserResponse[] users =
                client.get()
                        .uri(uri -> uri.path("/users").queryParam("search", search).build())
                        .retrieve()
                        .body(UserResponse[].class);
        return users == null ? List.of() : List.of(users);
    }

    private record RoleResponse(Role role) {}
}
