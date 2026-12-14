package ar.edu.austral.grupo10.snippet.dto;

import ar.edu.austral.grupo10.snippet.client.Role;
import ar.edu.austral.grupo10.snippet.model.FormatStatus;
import ar.edu.austral.grupo10.snippet.model.LintStatus;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import java.util.List;
import java.util.UUID;

// El detalle: incluye el contenido, las violaciones de linteo y el rol de quien lo pide. ownerName
// es
// null si no se pudo averiguar.
public record SnippetDetail(
        UUID id,
        String name,
        String description,
        String language,
        String version,
        String ownerId,
        String ownerName,
        String content,
        LintStatus lintStatus,
        FormatStatus formatStatus,
        List<ViolationResponse> violations,
        Role role) {

    public static SnippetDetail from(Snippet snippet, String ownerName, String content, Role role) {
        return new SnippetDetail(
                snippet.getId(),
                snippet.getName(),
                snippet.getDescription(),
                snippet.getLanguage(),
                snippet.getVersion(),
                snippet.getOwnerId(),
                ownerName,
                content,
                snippet.getLintStatus(),
                snippet.getFormatStatus(),
                snippet.getViolations().stream().map(ViolationResponse::from).toList(),
                role);
    }
}
