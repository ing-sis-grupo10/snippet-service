package ar.edu.austral.grupo10.snippet.jobs;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

public record FormatResult(
        @JsonProperty("snippetId") UUID id, Integer revision, Status status, String content)
        implements JobResult {

    public enum Status {
        DONE,
        FAILED
    }
}
