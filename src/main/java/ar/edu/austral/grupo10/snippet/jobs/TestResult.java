package ar.edu.austral.grupo10.snippet.jobs;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.UUID;

public record TestResult(
        @JsonProperty("testId") UUID id,
        Integer revision,
        boolean passed,
        List<String> outputs,
        String error)
        implements JobResult {}
