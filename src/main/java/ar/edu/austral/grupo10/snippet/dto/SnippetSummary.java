package ar.edu.austral.grupo10.snippet.dto;

import ar.edu.austral.grupo10.snippet.model.LintStatus;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import java.util.UUID;

// Lo que se muestra en el listado: sin contenido.
public record SnippetSummary(
        UUID id,
        String name,
        String description,
        String language,
        String version,
        String ownerId,
        LintStatus lintStatus) {

    public static SnippetSummary from(Snippet snippet) {
        return new SnippetSummary(
                snippet.getId(),
                snippet.getName(),
                snippet.getDescription(),
                snippet.getLanguage(),
                snippet.getVersion(),
                snippet.getOwnerId(),
                snippet.getLintStatus());
    }
}
