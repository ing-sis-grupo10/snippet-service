package ar.edu.austral.grupo10.snippet.service;

import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.ServiceUnavailableException;
import ar.edu.austral.grupo10.snippet.dto.UserResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    private static final Logger LOG = LoggerFactory.getLogger(UserService.class);

    private final PermissionClient permissions;

    public UserService(PermissionClient permissions) {
        this.permissions = permissions;
    }

    // Para el buscador de "compartir": no tiene sentido ofrecerse a uno mismo.
    public List<UserResponse> search(String userId, String text) {
        return permissions.searchUsers(text).stream()
                .filter(user -> !user.id().equals(userId))
                .toList();
    }

    // Los nombres para mostrar, por id. Es un dato de más: si no se pueden conseguir, la respuesta
    // sale igual, sin ellos.
    public Map<String, String> names(Set<String> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        try {
            return permissions.usersById(ids).stream()
                    .filter(user -> user.name() != null)
                    .collect(Collectors.toMap(UserResponse::id, UserResponse::name));
        } catch (ServiceUnavailableException e) {
            LOG.warn("No se pudieron conseguir los nombres de los usuarios", e);
            return Map.of();
        }
    }
}
