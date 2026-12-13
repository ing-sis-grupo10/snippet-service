package ar.edu.austral.grupo10.snippet.service;

import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.dto.UserResponse;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class UserService {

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
}
