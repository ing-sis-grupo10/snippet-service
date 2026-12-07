package ar.edu.austral.grupo10.snippet.repository;

import ar.edu.austral.grupo10.snippet.model.LintStatus;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

// Cada filtro es una condición; solo se agregan las que el usuario mandó.
public final class SnippetSpecifications {

    private SnippetSpecifications() {}

    public static Specification<Snippet> matching(
            Collection<UUID> ids, String name, String language, Boolean valid) {
        List<Specification<Snippet>> filters = new ArrayList<>();
        filters.add((root, query, cb) -> root.get("id").in(ids));
        if (name != null && !name.isBlank()) {
            String pattern = "%" + name.toLowerCase(Locale.ROOT) + "%";
            filters.add((root, query, cb) -> cb.like(cb.lower(root.get("name")), pattern));
        }
        if (language != null && !language.isBlank()) {
            filters.add((root, query, cb) -> cb.equal(root.get("language"), language));
        }
        if (valid != null) {
            LintStatus status = valid ? LintStatus.VALID : LintStatus.INVALID;
            filters.add((root, query, cb) -> cb.equal(root.get("lintStatus"), status));
        }
        return Specification.allOf(filters);
    }
}
