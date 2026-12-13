package ar.edu.austral.grupo10.snippet.repository;

import ar.edu.austral.grupo10.snippet.model.Snippet;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

// JpaSpecificationExecutor permite armar el WHERE del listado según los filtros que lleguen.
public interface SnippetRepository
        extends JpaRepository<Snippet, UUID>, JpaSpecificationExecutor<Snippet> {

    // Trae también las violaciones: se usan después, con la transacción ya cerrada.
    @Override
    @EntityGraph(attributePaths = "violations")
    Optional<Snippet> findById(UUID id);
}
