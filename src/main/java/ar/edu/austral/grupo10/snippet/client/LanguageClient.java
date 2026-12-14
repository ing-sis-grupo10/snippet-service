package ar.edu.austral.grupo10.snippet.client;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClient.RequestHeadersSpec;
import org.springframework.web.client.RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse;
import org.springframework.web.client.RestClientException;

// Habla con el servicio de un lenguaje. Todos cumplen el mismo contrato (contracts.md), así que
// esta
// clase sirve para cualquiera: no sabe de cuál se trata. Se obtiene con Languages.get(nombre).
public class LanguageClient {

    private final String language;
    private final RestClient client;

    LanguageClient(String language, RestClient client) {
        this.language = language;
        this.client = client;
    }

    // El nombre con el que se guarda en el snippet.
    public String language() {
        return language;
    }

    public LanguageInfo info() {
        return call(client.get().uri("/info"), LanguageInfo.class);
    }

    // Si el código no es válido, lanza InvalidCodeException con los errores.
    public void validate(String content, String version) {
        post("/validate", Map.of("content", content, "version", version), ValidResponse.class);
    }

    // Por ahora con las reglas por defecto; las reglas de cada usuario llegan con el #14.
    public List<Diagnostic> lint(String content, String version) {
        return post("/lint", Map.of("content", content, "version", version), LintResponse.class)
                .violations();
    }

    // Devuelve el código formateado. También con las reglas por defecto, hasta el #11.
    public String format(String content, String version) {
        return post("/format", Map.of("content", content, "version", version), FormatResponse.class)
                .content();
    }

    public TestRunResult runTest(
            String content, String version, List<String> inputs, List<String> expectedOutputs) {
        return post(
                "/test",
                Map.of(
                        "content", content,
                        "version", version,
                        "inputs", inputs,
                        "expectedOutputs", expectedOutputs),
                TestRunResult.class);
    }

    private <T> T post(String path, Map<String, Object> body, Class<T> type) {
        return call(client.post().uri(path).body(body), type);
    }

    private <T> T call(RequestHeadersSpec<?> request, Class<T> type) {
        return ServiceCall.call(
                language, () -> request.exchange((sent, response) -> read(response, type)));
    }

    private <T> T read(ConvertibleClientHttpResponse response, Class<T> type) throws IOException {
        int status = response.getStatusCode().value();
        return switch (status) {
            case 200 -> body(response, type);
            case 400 ->
                    throw new LanguageRequestException(
                            body(response, MessageResponse.class).message());
            case 422 ->
                    throw new InvalidCodeException(body(response, ErrorsResponse.class).errors());
            default -> throw new RestClientException("Respondió " + status);
        };
    }

    private static <T> T body(ConvertibleClientHttpResponse response, Class<T> type) {
        T body = response.bodyTo(type);
        if (body == null) {
            throw new RestClientException("Respondió sin contenido");
        }
        return body;
    }

    private record ValidResponse(boolean valid) {}

    private record LintResponse(List<Diagnostic> violations) {}

    private record FormatResponse(String content) {}

    private record ErrorsResponse(List<Diagnostic> errors) {}

    private record MessageResponse(String message) {}
}
