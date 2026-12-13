package ar.edu.austral.grupo10.snippet.repository;

import ar.edu.austral.grupo10.snippet.model.TestCase;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TestCaseRepository extends JpaRepository<TestCase, UUID> {

    List<TestCase> findBySnippetIdOrderByName(UUID snippetId);

    Optional<TestCase> findByIdAndSnippetId(UUID id, UUID snippetId);

    void deleteBySnippetId(UUID snippetId);
}
