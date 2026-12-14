package ar.edu.austral.grupo10.snippet.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// Las reglas que un usuario cambió en un lenguaje. Valen para los snippets de los que es owner.
@Entity
@Table(name = "user_rules")
public class UserRules {

    @EmbeddedId private Id id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private List<Rule> rules;

    protected UserRules() {}

    public UserRules(Id id, List<Rule> rules) {
        this.id = id;
        this.rules = rules;
    }

    public Id getId() {
        return id;
    }

    public List<Rule> getRules() {
        return rules;
    }

    @Embeddable
    public record Id(
            @Column(name = "user_id", nullable = false) String userId,
            @Column(nullable = false) String language,
            @Enumerated(EnumType.STRING) @Column(nullable = false) RuleKind kind) {}
}
