package ar.edu.austral.grupo10.snippet.repository;

import ar.edu.austral.grupo10.snippet.model.LanguageVersion;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface LanguageVersionRepository extends JpaRepository<LanguageVersion, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from LanguageVersion v where v.language = :language")
    Optional<LanguageVersion> findForUpdate(String language);

    // Las que faltan revalidar y no se volvieron a anunciar desde announcedBefore.
    @Query(
            """
            select v.language from LanguageVersion v
            where v.revalidated = false and v.announcedAt < :announcedBefore
            """)
    List<String> findToRevalidate(Instant announcedBefore);

    // Devuelve 1 si la marcó, y 0 si otra réplica se adelantó o justo llegó otro anuncio.
    @Modifying
    @Query(
            """
            update LanguageVersion v set v.revalidated = true
            where v.language = :language and v.revalidated = false
                and v.announcedAt < :announcedBefore
            """)
    int markRevalidated(String language, Instant announcedBefore);
}
