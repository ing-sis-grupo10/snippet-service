package ar.edu.austral.grupo10.snippet.live;

import ar.edu.austral.grupo10.snippet.dto.SnippetDetail;
import ar.edu.austral.grupo10.snippet.service.TestRun;
import java.util.List;

// Con esto arranca el servicio de lenguaje. Sin expectedOutputs no es un test: los inputs se piden.
record StartMessage(
        String type,
        String content,
        String version,
        List<String> inputs,
        List<String> expectedOutputs) {

    static StartMessage of(SnippetDetail snippet) {
        return new StartMessage("start", snippet.content(), snippet.version(), null, null);
    }

    static StartMessage of(TestRun test) {
        return new StartMessage(
                "start", test.content(), test.version(), test.inputs(), test.expectedOutputs());
    }
}
