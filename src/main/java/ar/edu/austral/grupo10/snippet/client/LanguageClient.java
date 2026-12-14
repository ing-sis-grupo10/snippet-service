package ar.edu.austral.grupo10.snippet.client;

import ar.edu.austral.grupo10.snippet.model.Rule;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClient.RequestHeadersSpec;
import org.springframework.web.client.RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse;
import org.springframework.web.client.RestClientException;

// Habla con el servicio de un lenguaje. Todos cumplen el mismo contrato (contracts.md), así que
// esta
// clase sirve para cualquiera: no sabe de cuál se trata. Se obtiene con Languages.get(nombre).
public class LanguageClient {

    private static final Logger LOG = LoggerFactory.getLogger(LanguageClient.class);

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

    // El catálogo: todas las reglas de esa versión, con sus valores por defecto.
    public List<RuleDefinition> rules(RuleKind kind, String version) {
        String uri = "/rules" + path(kind) + "?version={version}";
        return List.of(call(client.get().uri(uri, version), RuleDefinition[].class));
    }

    // Si alguna es inválida, lanza LanguageRequestException con el motivo. El lenguaje las controla
    // antes que el código, así que alcanza con mandarle un programa vacío.
    public void checkRules(RuleKind kind, String version, List<Rule> rules) {
        try {
            post(path(kind), process("", version, rules), Object.class);
        } catch (InvalidCodeException e) {
            LOG.debug("{} no acepta un programa vacío, pero sí las reglas", language, e);
        }
    }

    // Las reglas que no se envían toman el valor del catálogo.
    public List<Diagnostic> lint(String content, String version, List<Rule> rules) {
        return post(path(RuleKind.LINT), process(content, version, rules), LintResponse.class)
                .violations();
    }

    public String format(String content, String version, List<Rule> rules) {
        return post(path(RuleKind.FORMAT), process(content, version, rules), FormatResponse.class)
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

    // "/lint" o "/format".
    private static String path(RuleKind kind) {
        return "/" + kind.name().toLowerCase(Locale.ROOT);
    }

    private static Map<String, Object> process(String content, String version, List<Rule> rules) {
        return Map.of("content", content, "version", version, "rules", rules);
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
