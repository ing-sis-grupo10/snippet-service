package ar.edu.austral.grupo10.snippet.service;

import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.Role;
import java.util.UUID;
import org.springframework.stereotype.Component;

// Qué puede hacer un usuario sobre un snippet. Cada método hace una sola consulta a
// permission-service.
@Component
public class SnippetAccess {

    private final PermissionClient permissions;

    public SnippetAccess(PermissionClient permissions) {
        this.permissions = permissions;
    }

    // Si no tiene ningún permiso, para él el snippet "no existe".
    public Role requireRole(String userId, UUID snippetId) {
        return permissions
                .roleOf(userId, snippetId)
                .orElseThrow(() -> new SnippetNotFoundException(snippetId));
    }

    public void requireOwner(String userId, UUID snippetId) {
        if (requireRole(userId, snippetId) != Role.OWNER) {
            throw new NotOwnerException();
        }
    }
}
