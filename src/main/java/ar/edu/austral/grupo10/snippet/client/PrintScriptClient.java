package ar.edu.austral.grupo10.snippet.client;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class PrintScriptClient {

    private final RestClient client;

    public PrintScriptClient(
            RestClient.Builder builder, @Value("${services.printscript.url}") String url) {
        this.client = builder.baseUrl(url).build();
    }

    // Lista vacía = el snippet es válido.
    public List<Diagnostic> validate(String content, String version) {
        return client.post()
                .uri("/validate")
                .body(Map.of("content", content, "version", version))
                .exchange(
                        (request, response) -> {
                            if (response.getStatusCode()
                                    .isSameCodeAs(HttpStatus.UNPROCESSABLE_CONTENT)) {
                                return response.bodyTo(ErrorsResponse.class).errors();
                            }
                            if (response.getStatusCode().isError()) {
                                // Por ejemplo, una versión que no existe.
                                throw new IllegalArgumentException(
                                        "PrintScript rechazó el pedido: "
                                                + response.getStatusCode());
                            }
                            return List.<Diagnostic>of();
                        });
    }

    // Por ahora con las reglas por defecto; las reglas de cada usuario llegan con el #14.
    public List<Diagnostic> lint(String content, String version) {
        LintResponse response =
                client.post()
                        .uri("/lint")
                        .body(Map.of("content", content, "version", version))
                        .retrieve()
                        .body(LintResponse.class);
        return response == null ? List.of() : response.violations();
    }

    public TestRunResult runTest(
            String content, String version, List<String> inputs, List<String> expectedOutputs) {
        return client.post()
                .uri("/test")
                .body(
                        Map.of(
                                "content", content,
                                "version", version,
                                "inputs", inputs,
                                "expectedOutputs", expectedOutputs))
                .retrieve()
                .body(TestRunResult.class);
    }

    private record ErrorsResponse(List<Diagnostic> errors) {}

    // "violations" es el nombre del campo en la respuesta de printscript-service: tiene que
    // coincidir.
    private record LintResponse(List<Diagnostic> violations) {}
}
