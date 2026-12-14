package ar.edu.austral.grupo10.snippet.jobs;

import ar.edu.austral.grupo10.snippet.client.Diagnostic;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.UUID;

public record LintResult(
        @JsonProperty("snippetId") UUID id,
        Integer revision,
        Status status,
        List<Diagnostic> violations)
        implements JobResult {

    public enum Status {
        VALID,
        INVALID,
        FAILED
    }
}
