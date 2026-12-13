package ar.edu.austral.grupo10.snippet.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

// Agregar un lenguaje es solo configuración: con su URL alcanza para que el servicio lo conozca.
@SpringBootTest(
        properties = {
            "AUTH0_DOMAIN=test.example.com",
            "AUTH0_AUDIENCE=https://test-api",
            "languages.python.url=http://python-service:8080"
        })
class LanguageConfigurationTest {

    @Autowired private Languages languages;

    @Test
    void aNewLanguageOnlyNeedsItsUrl() {
        assertThat(languages.get("printscript").language()).isEqualTo("printscript");
        assertThat(languages.get("python").language()).isEqualTo("python");
    }
}
