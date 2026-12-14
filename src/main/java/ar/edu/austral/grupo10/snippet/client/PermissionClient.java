package ar.edu.austral.grupo10.snippet.client;

import ar.edu.austral.grupo10.snippet.dto.UserResponse;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
public class PermissionClient {

    private static final String SERVICE = "permisos";

    private final RestClient client;

    public PermissionClient(
            RestClient.Builder builder, @Value("${services.permission.url}") String url) {
        this.client = builder.baseUrl(url).build();
    }

    public void grant(String userId, UUID snippetId, Role role) {
        ServiceCall.call(
                SERVICE,
                () ->
                        client.post()
                                .uri("/permissions")
                                .body(
                                        Map.of(
                                                "userId",
                                                userId,
                                                "snippetId",
                                                snippetId,
                                                "role",
                                                role))
                                .retrieve()
                                .toBodilessEntity());
    }

    // Vacío si el usuario no tiene ningún permiso sobre el snippet (permission-service da 404).
    public Optional<Role> roleOf(String userId, UUID snippetId) {
        return ServiceCall.call(SERVICE, () -> findRole(userId, snippetId));
    }

    private Optional<Role> findRole(String userId, UUID snippetId) {
        try {
            RoleResponse response =
                    client.get()
                            .uri(
                                    uri ->
                                            uri.path("/permissions/check")
                                                    .queryParam("userId", userId)
                                                    .queryParam("snippetId", snippetId)
                                                    .build())
                            .retrieve()
                            .body(RoleResponse.class);
            return Optional.ofNullable(response).map(RoleResponse::role);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    public List<UUID> snippetIds(String userId, Relation relation) {
        UUID[] ids =
                ServiceCall.call(
                        SERVICE,
                        () ->
                                client.get()
                                        .uri(
                                                uri ->
                                                        uri.path("/permissions/snippets")
                                                                .queryParam("userId", userId)
                                                                .queryParam("relation", relation)
                                                                .build())
                                        .retrieve()
                                        .body(UUID[].class));
        return ids == null ? List.of() : List.of(ids);
    }

    public void deleteBySnippet(UUID snippetId) {
        ServiceCall.call(
                SERVICE,
                () ->
                        client.delete()
                                .uri("/permissions/snippets/{id}", snippetId)
                                .retrieve()
                                .toBodilessEntity());
    }

    public List<UserResponse> searchUsers(String search) {
        return users("search", search);
    }

    // Los que no existen no vienen en la respuesta.
    public List<UserResponse> usersById(Collection<String> ids) {
        return users("ids", String.join(",", ids));
    }

    private List<UserResponse> users(String filter, String value) {
        UserResponse[] users =
                ServiceCall.call(
                        SERVICE,
                        () ->
                                client.get()
                                        .uri(
                                                uri ->
                                                        uri.path("/users")
                                                                .queryParam(filter, value)
                                                                .build())
                                        .retrieve()
                                        .body(UserResponse[].class));
        return users == null ? List.of() : List.of(users);
    }

    private record RoleResponse(Role role) {}
}
