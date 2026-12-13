package ar.edu.austral.grupo10.snippet.client;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

// Los lenguajes disponibles salen de la configuración (languages.<lenguaje>.url): agregar uno es
// sumar su URL, sin tocar el código.
@Component
public class Languages {

    private static final Logger LOG = LoggerFactory.getLogger(Languages.class);

    private final Map<String, LanguageClient> clients = new TreeMap<>();

    public Languages(RestClient.Builder builder, LanguageProperties properties) {
        properties
                .languages()
                .forEach(
                        (name, language) ->
                                clients.put(
                                        normalize(name),
                                        new LanguageClient(
                                                normalize(name),
                                                builder.clone().baseUrl(language.url()).build())));
    }

    public LanguageClient get(String name) {
        LanguageClient client = name == null ? null : clients.get(normalize(name));
        if (client == null) {
            throw new LanguageRequestException("Lenguaje no soportado: " + name);
        }
        return client;
    }

    // Se les pregunta a todos a la vez. Si uno no responde se lo deja afuera: los demás se pueden
    // seguir usando.
    public List<LanguageInfo> available() {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<CompletableFuture<Optional<LanguageInfo>>> answers =
                    clients.values().stream()
                            .map(c -> CompletableFuture.supplyAsync(() -> infoOf(c), executor))
                            .toList();
            return answers.stream().map(CompletableFuture::join).flatMap(Optional::stream).toList();
        }
    }

    private static Optional<LanguageInfo> infoOf(LanguageClient client) {
        try {
            return Optional.of(client.info());
        } catch (ServiceUnavailableException e) {
            LOG.warn("No se pudo consultar el lenguaje {}", client.language(), e);
            return Optional.empty();
        }
    }

    private static String normalize(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
