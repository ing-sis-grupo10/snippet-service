package ar.edu.austral.grupo10.snippet.client;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

// languages.<lenguaje>.url en application.yaml, o la variable de entorno LANGUAGES_<LENGUAJE>_URL.
@ConfigurationProperties
public record LanguageProperties(Map<String, Language> languages) {

    public LanguageProperties {
        languages = languages == null ? Map.of() : Map.copyOf(languages);
    }

    public record Language(String url) {}
}
