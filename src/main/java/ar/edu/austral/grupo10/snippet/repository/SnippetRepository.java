package ar.edu.austral.grupo10.snippet.repository;

import ar.edu.austral.grupo10.snippet.model.PendingJob;
import ar.edu.austral.grupo10.snippet.model.Snippet;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

// JpaSpecificationExecutor permite armar el WHERE del listado según los filtros que lleguen.
public interface SnippetRepository
        extends JpaRepository<Snippet, UUID>, JpaSpecificationExecutor<Snippet> {

    // Trae también las violaciones: se usan después, con la transacción ya cerrada.
    @Override
    @EntityGraph(attributePaths = "violations")
    Optional<Snippet> findById(UUID id);

    // Para modificarlo: hasta el final de la transacción nadie más lo cambia. Sin esto, un
    // resultado de la cola y una edición simultánea se pisarían.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Snippet s where s.id = :id")
    Optional<Snippet> findForUpdate(UUID id);

    // Marca todos los snippets del usuario en ese lenguaje, en una sola sentencia.
    @Modifying
    @Query(
            """
            update Snippet s
            set s.lintStatus = PENDING, s.lintRevision = s.lintRevision + 1, s.lintSentAt = null
            where s.ownerId = :ownerId and s.language = :language
            """)
    void startLint(String ownerId, String language);

    // Los de todos los usuarios.
    @Modifying
    @Query(
            """
            update Snippet s
            set s.lintStatus = PENDING, s.lintRevision = s.lintRevision + 1, s.lintSentAt = null
            where s.language = :language
            """)
    void startLint(String language);

    @Modifying
    @Query(
            """
            update Snippet s
            set s.formatStatus = PENDING, s.formatRevision = s.formatRevision + 1,
                s.formatSentAt = null
            where s.ownerId = :ownerId and s.language = :language
            """)
    void startFormat(String ownerId, String language);

    // Lo que falta enviar a la cola, o se envió antes de sentBefore y nunca se respondió.
    @Query(
            """
            select new ar.edu.austral.grupo10.snippet.model.PendingJob(
                s.id, s.lintRevision, s.language)
            from Snippet s
            where s.lintStatus = PENDING and (s.lintSentAt is null or s.lintSentAt < :sentBefore)
            """)
    List<PendingJob> findLintToSend(Instant sentBefore);

    @Query(
            """
            select new ar.edu.austral.grupo10.snippet.model.PendingJob(
                s.id, s.formatRevision, s.language)
            from Snippet s
            where s.formatStatus = PENDING
                and (s.formatSentAt is null or s.formatSentAt < :sentBefore)
            """)
    List<PendingJob> findFormatToSend(Instant sentBefore);

    @Transactional
    @Modifying
    @Query(
            "update Snippet s set s.lintSentAt = :now where s.id = :id and s.lintRevision = :revision")
    void markLintSent(UUID id, int revision, Instant now);

    @Transactional
    @Modifying
    @Query(
            "update Snippet s set s.formatSentAt = :now"
                    + " where s.id = :id and s.formatRevision = :revision")
    void markFormatSent(UUID id, int revision, Instant now);
}
