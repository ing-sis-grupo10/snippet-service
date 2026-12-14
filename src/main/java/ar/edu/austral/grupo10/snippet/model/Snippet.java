package ar.edu.austral.grupo10.snippet.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// Solo los datos del snippet: el contenido vive en el asset-service.
@Entity
public class Snippet {

    // No lo genera la base: hace falta antes de guardar la fila, para crear el permiso.
    @Id private UUID id;

    // El archivo con el código vigente en asset-service. Al editar cambia por uno nuevo.
    @Column(name = "content_id", nullable = false)
    private UUID contentId;

    // El "sub" del JWT de quien lo creó.
    @Column(name = "owner_id", nullable = false)
    private String ownerId;

    @Column(nullable = false)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false)
    private String language;

    @Column(nullable = false)
    private String version;

    @Enumerated(EnumType.STRING)
    @Column(name = "lint_status", nullable = false)
    private LintStatus lintStatus;

    @Column(name = "lint_revision", nullable = false)
    private int lintRevision;

    @Enumerated(EnumType.STRING)
    @Column(name = "format_status", nullable = false)
    private FormatStatus formatStatus;

    @Column(name = "format_revision", nullable = false)
    private int formatRevision;

    // El archivo con el código formateado. Solo vale si formatStatus es DONE: mientras se vuelve a
    // formatear queda el anterior, para poder borrarlo al reemplazarlo.
    @Column(name = "formatted_content_id")
    private UUID formattedContentId;

    // Cuándo se envió a la cola el trabajo de la revisión actual; null si falta enviarlo.
    @Column(name = "lint_sent_at")
    private Instant lintSentAt;

    @Column(name = "format_sent_at")
    private Instant formatSentAt;

    @ElementCollection
    @CollectionTable(name = "lint_violation", joinColumns = @JoinColumn(name = "snippet_id"))
    @OrderBy("line, column")
    private List<LintViolation> violations = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Snippet() {}

    public Snippet(
            UUID id,
            UUID contentId,
            String ownerId,
            String name,
            String description,
            String language,
            String version) {
        this.id = id;
        this.contentId = contentId;
        this.ownerId = ownerId;
        this.name = name;
        this.description = description;
        this.language = language;
        this.version = version;
        this.lintStatus = LintStatus.PENDING;
        this.formatStatus = FormatStatus.PENDING;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void update(
            UUID contentId, String name, String description, String language, String version) {
        this.contentId = contentId;
        this.name = name;
        this.description = description;
        this.language = language;
        this.version = version;
        this.updatedAt = Instant.now();
    }

    // Cada linteo nuevo sube la revisión: así se descartan los resultados viejos que lleguen
    // después.
    public void startLint() {
        this.lintStatus = LintStatus.PENDING;
        this.lintRevision++;
        this.lintSentAt = null;
    }

    public boolean isLintPending(int revision) {
        return lintStatus == LintStatus.PENDING && lintRevision == revision;
    }

    public void finishLint(List<LintViolation> found) {
        this.violations.clear();
        this.violations.addAll(found);
        this.lintStatus = found.isEmpty() ? LintStatus.VALID : LintStatus.INVALID;
    }

    public void failLint() {
        this.violations.clear();
        this.lintStatus = LintStatus.FAILED;
    }

    public void startFormat() {
        this.formatStatus = FormatStatus.PENDING;
        this.formatRevision++;
        this.formatSentAt = null;
    }

    public boolean isFormatPending(int revision) {
        return formatStatus == FormatStatus.PENDING && formatRevision == revision;
    }

    public void finishFormat(UUID contentId) {
        this.formattedContentId = contentId;
        this.formatStatus = FormatStatus.DONE;
    }

    public void failFormat() {
        this.formatStatus = FormatStatus.FAILED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getContentId() {
        return contentId;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getLanguage() {
        return language;
    }

    public String getVersion() {
        return version;
    }

    public LintStatus getLintStatus() {
        return lintStatus;
    }

    public int getLintRevision() {
        return lintRevision;
    }

    public FormatStatus getFormatStatus() {
        return formatStatus;
    }

    public int getFormatRevision() {
        return formatRevision;
    }

    public UUID getFormattedContentId() {
        return formattedContentId;
    }

    public List<LintViolation> getViolations() {
        return violations;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
