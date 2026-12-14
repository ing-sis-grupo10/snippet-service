package ar.edu.austral.grupo10.snippet.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

// La última versión que informó un lenguaje, y si sus snippets ya se volvieron a validar con ella.
@Entity
@Table(name = "language_version")
public class LanguageVersion {

    @Id private String language;

    @Column(name = "implementation_version", nullable = false)
    private String implementationVersion;

    @Column(name = "announced_at", nullable = false)
    private Instant announcedAt;

    @Column(nullable = false)
    private boolean revalidated;

    protected LanguageVersion() {}

    public LanguageVersion(String language, String implementationVersion) {
        this.language = language;
        this.implementationVersion = implementationVersion;
        this.announcedAt = Instant.now();
    }

    // Si es la misma versión solo cambia la fecha: es un reinicio, u otra réplica que arrancó.
    public void announce(String version) {
        if (!implementationVersion.equals(version)) {
            this.implementationVersion = version;
            this.revalidated = false;
        }
        this.announcedAt = Instant.now();
    }

    public String getLanguage() {
        return language;
    }

    public String getImplementationVersion() {
        return implementationVersion;
    }

    public boolean isRevalidated() {
        return revalidated;
    }
}
