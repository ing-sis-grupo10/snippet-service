package ar.edu.austral.grupo10.snippet.repository;

import ar.edu.austral.grupo10.snippet.model.PendingJob;
import ar.edu.austral.grupo10.snippet.model.TestCase;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface TestCaseRepository extends JpaRepository<TestCase, UUID> {

    List<TestCase> findBySnippetIdOrderByName(UUID snippetId);

    Optional<TestCase> findByIdAndSnippetId(UUID id, UUID snippetId);

    void deleteBySnippetId(UUID snippetId);

    // Para guardar un resultado: hasta el final de la transacción nadie más lo cambia.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TestCase t where t.id = :id")
    Optional<TestCase> findForUpdate(UUID id);

    // El test y su snippet leídos a la vez: así el código corresponde a la revisión.
    @Query("select t from TestCase t join fetch t.snippet where t.id = :id")
    Optional<TestCase> findWithSnippet(UUID id);

    // Deja para correr todos los tests del snippet. El resultado anterior era del código viejo.
    @Modifying
    @Query(
            """
            update TestCase t
            set t.lastStatus = PENDING, t.runRevision = t.runRevision + 1, t.sentAt = null,
                t.lastOutputs = null, t.lastError = null, t.lastRunAt = null
            where t.snippet.id = :snippetId
            """)
    void startRuns(UUID snippetId);

    // Lo que falta enviar a la cola, o se envió antes de sentBefore y nunca se respondió.
    @Query(
            """
            select new ar.edu.austral.grupo10.snippet.model.PendingJob(
                t.id, t.runRevision, t.snippet.language)
            from TestCase t
            where t.lastStatus = PENDING and (t.sentAt is null or t.sentAt < :sentBefore)
            """)
    List<PendingJob> findRunsToSend(Instant sentBefore);

    @Transactional
    @Modifying
    @Query("update TestCase t set t.sentAt = :now where t.id = :id and t.runRevision = :revision")
    void markRunSent(UUID id, int revision, Instant now);
}
