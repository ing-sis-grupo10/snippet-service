package ar.edu.austral.grupo10.snippet.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ar.edu.austral.grupo10.snippet.model.Rule;
import ar.edu.austral.grupo10.snippet.model.RuleKind;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

// Con dos lenguajes cargados por configuración: ninguno tiene código propio en snippet-service.
class LanguagesTest {

    private MockRestServiceServer server;
    private Languages languages;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
        languages =
                new Languages(
                        builder,
                        new LanguageProperties(
                                Map.of(
                                        "printscript",
                                        new LanguageProperties.Language("http://ps"),
                                        "python",
                                        new LanguageProperties.Language("http://py"))));
    }

    private void respond(String url, HttpStatus status, String body) {
        server.expect(requestTo(url))
                .andRespond(withStatus(status).contentType(MediaType.APPLICATION_JSON).body(body));
    }

    @Test
    void eachLanguageUsesItsOwnUrl() {
        server.expect(requestTo("http://ps/validate"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"content\":\"println(1);\",\"version\":\"1.1\"}"))
                .andRespond(withSuccess("{\"valid\":true}", MediaType.APPLICATION_JSON));
        respond("http://py/validate", HttpStatus.OK, "{\"valid\":true}");

        languages.get("printscript").validate("println(1);", "1.1");
        languages.get("Python").validate("print(1)", "3");
        server.verify();
    }

    @Test
    void unknownLanguageIsRejected() {
        assertThatThrownBy(() -> languages.get("cobol"))
                .isInstanceOf(LanguageRequestException.class)
                .hasMessage("Lenguaje no soportado: cobol");
        assertThatThrownBy(() -> languages.get(null)).isInstanceOf(LanguageRequestException.class);
    }

    @Test
    void invalidCodeCarriesTheErrors() {
        respond(
                "http://ps/validate",
                HttpStatus.UNPROCESSABLE_CONTENT,
                "{\"errors\":[{\"rule\":null,\"message\":\"Falta ;\",\"line\":1,\"column\":9}]}");
        LanguageClient client = languages.get("printscript");

        InvalidCodeException e =
                catchThrowableOfType(
                        InvalidCodeException.class, () -> client.validate("let x", "1.1"));
        assertThat(e.getErrors()).containsExactly(new Diagnostic(null, "Falta ;", 1, 9));
    }

    @Test
    void badRequestKeepsTheMessageOfTheLanguage() {
        respond(
                "http://ps/validate",
                HttpStatus.BAD_REQUEST,
                "{\"message\":\"Versión no soportada: 9.9\"}");
        LanguageClient client = languages.get("printscript");

        assertThatThrownBy(() -> client.validate("x", "9.9"))
                .isInstanceOf(LanguageRequestException.class)
                .hasMessage("Versión no soportada: 9.9");
    }

    @ParameterizedTest
    @EnumSource(
            value = HttpStatus.class,
            names = {"INTERNAL_SERVER_ERROR", "NOT_FOUND", "BAD_GATEWAY"})
    void unexpectedStatusIsUnavailable(HttpStatus status) {
        respond("http://ps/validate", status, "{}");
        LanguageClient client = languages.get("printscript");

        assertThatThrownBy(() -> client.validate("x", "1.1"))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void noConnectionOrUnreadableAnswerIsUnavailable() {
        server.expect(requestTo("http://ps/validate"))
                .andRespond(withException(new IOException("sin conexión")));
        respond("http://ps/lint", HttpStatus.OK, "esto no es JSON");
        respond("http://ps/info", HttpStatus.OK, "");
        LanguageClient client = languages.get("printscript");

        assertThatThrownBy(() -> client.validate("x", "1.1"))
                .isInstanceOf(ServiceUnavailableException.class);
        assertThatThrownBy(() -> client.lint("x", "1.1", List.of()))
                .isInstanceOf(ServiceUnavailableException.class);
        assertThatThrownBy(client::info).isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void formats() {
        server.expect(requestTo("http://ps/format"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(
                        content()
                                .json(
                                        "{\"content\":\"println( 1 );\",\"version\":\"1.1\","
                                                + "\"rules\":[{\"name\":\"indent\","
                                                + "\"enabled\":true,\"value\":4}]}"))
                .andRespond(
                        withSuccess("{\"content\":\"println(1);\"}", MediaType.APPLICATION_JSON));

        List<Rule> rules = List.of(new Rule("indent", true, 4));
        assertThat(languages.get("printscript").format("println( 1 );", "1.1", rules))
                .isEqualTo("println(1);");
        server.verify();
    }

    @Test
    void readsTheCatalogOfAVersion() {
        respond(
                "http://ps/rules/lint?version=1.0",
                HttpStatus.OK,
                "[{\"name\":\"naming\",\"description\":\"Nombres\",\"type\":\"enum\","
                        + "\"options\":[\"camel\",\"snake\"],\"enabled\":true,"
                        + "\"value\":\"camel\"}]");

        List<String> options = List.of("camel", "snake");
        assertThat(languages.get("printscript").rules(RuleKind.LINT, "1.0"))
                .containsExactly(
                        new RuleDefinition("naming", "Nombres", "enum", options, true, "camel"));
    }

    @Test
    void theLanguageDecidesIfTheRulesAreValid() {
        List<Rule> rules = List.of(new Rule("indent", true, "x"));
        respond("http://ps/format", HttpStatus.BAD_REQUEST, "{\"message\":\"Valor inválido\"}");
        // Python no acepta un programa vacío: ese 422 no es por las reglas.
        respond("http://py/format", HttpStatus.UNPROCESSABLE_CONTENT, "{\"errors\":[]}");

        LanguageClient printScript = languages.get("printscript");
        assertThatThrownBy(() -> printScript.checkRules(RuleKind.FORMAT, "1.1", rules))
                .isInstanceOf(LanguageRequestException.class)
                .hasMessage("Valor inválido");
        languages.get("python").checkRules(RuleKind.FORMAT, "3", rules);
        server.verify();
    }

    @Test
    void lintsAndRunsTests() {
        respond(
                "http://ps/lint",
                HttpStatus.OK,
                "{\"violations\":[{\"rule\":\"identifier_format\",\"message\":\"camelCase\","
                        + "\"line\":1,\"column\":5}]}");
        respond(
                "http://ps/test",
                HttpStatus.OK,
                "{\"passed\":true,\"outputs\":[\"1\"],\"error\":null}");
        LanguageClient client = languages.get("printscript");

        assertThat(client.lint("let my_var: number = 1;", "1.1", List.of()))
                .containsExactly(new Diagnostic("identifier_format", "camelCase", 1, 5));
        assertThat(client.runTest("println(1);", "1.1", List.of(), List.of("1")))
                .isEqualTo(new TestRunResult(true, List.of("1"), null));
    }

    @Test
    void aLanguageThatIsDownDoesNotHideTheOthers() {
        respond(
                "http://ps/info",
                HttpStatus.OK,
                "{\"language\":\"printscript\",\"versions\":[\"1.0\",\"1.1\"],"
                        + "\"defaultVersion\":\"1.1\",\"implementationVersion\":\"3.1.0\","
                        + "\"contractVersion\":\"1\",\"extension\":\"ps\"}");
        respond("http://py/info", HttpStatus.INTERNAL_SERVER_ERROR, "{}");

        assertThat(languages.available())
                .containsExactly(
                        new LanguageInfo("printscript", List.of("1.0", "1.1"), "1.1", "ps"));
    }
}
