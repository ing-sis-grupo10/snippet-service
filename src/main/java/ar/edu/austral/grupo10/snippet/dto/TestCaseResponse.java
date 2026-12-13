package ar.edu.austral.grupo10.snippet.dto;

import ar.edu.austral.grupo10.snippet.model.TestCase;
import ar.edu.austral.grupo10.snippet.model.TestStatus;
import java.util.List;
import java.util.UUID;

public record TestCaseResponse(
        UUID id,
        String name,
        List<String> inputs,
        List<String> expectedOutputs,
        TestStatus lastStatus) {

    public static TestCaseResponse from(TestCase testCase) {
        return new TestCaseResponse(
                testCase.getId(),
                testCase.getName(),
                testCase.getInputs(),
                testCase.getExpectedOutputs(),
                testCase.getLastStatus());
    }
}
