package ar.edu.austral.grupo10.snippet.dto;

import ar.edu.austral.grupo10.snippet.model.TestCase;
import ar.edu.austral.grupo10.snippet.model.TestStatus;
import java.util.List;
import java.util.UUID;

// lastOutputs y lastError dicen por qué falló. Hacen falta para los tests automáticos: nadie está
// esperando la respuesta cuando corren.
public record TestCaseResponse(
        UUID id,
        String name,
        List<String> inputs,
        List<String> expectedOutputs,
        TestStatus lastStatus,
        List<String> lastOutputs,
        String lastError) {

    public static TestCaseResponse from(TestCase testCase) {
        return new TestCaseResponse(
                testCase.getId(),
                testCase.getName(),
                testCase.getInputs(),
                testCase.getExpectedOutputs(),
                testCase.getLastStatus(),
                testCase.getLastOutputs(),
                testCase.getLastError());
    }
}
