package ar.edu.austral.grupo10.snippet.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

// Cada carpeta de cases/invalid-requests es un caso: input.json es el pedido y expected.json la
// respuesta. Para agregar uno nuevo no hace falta tocar este archivo.
@SpringBootTest(properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
@AutoConfigureMockMvc
class InvalidRequestsCasesTest {

    private static final Path CASES = Path.of("src/test/resources/cases/invalid-requests");
    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired private MockMvc mvc;

    @MockitoBean private AssetClient assets;
    @MockitoBean private PermissionClient permissions;
    @MockitoBean private Languages languages;

    static List<String> cases() throws IOException {
        try (Stream<Path> folders = Files.list(CASES)) {
            return folders.map(folder -> CASES.relativize(folder).toString()).sorted().toList();
        }
    }

    @ParameterizedTest
    @MethodSource("cases")
    void invalidRequestIsRejected(String name) throws Exception {
        JsonNode input = read(name, "input.json");
        JsonNode expected = read(name, "expected.json");

        String response =
                mvc.perform(toRequest(input))
                        .andExpect(status().is(expected.get("status").asInt()))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);

        JSONAssert.assertEquals(expected.get("body").toString(), response, JSONCompareMode.STRICT);
        verifyNoInteractions(assets, permissions, languages);
    }

    private static JsonNode read(String name, String file) throws IOException {
        return JSON.readTree(Files.readString(CASES.resolve(name).resolve(file)));
    }

    private static MockHttpServletRequestBuilder toRequest(JsonNode input) {
        MockHttpServletRequestBuilder builder =
                request(
                                HttpMethod.valueOf(input.get("method").asString()),
                                input.get("path").asString())
                        .with(
                                jwt().jwt(j -> j.subject("auth0|ana"))
                                        .authorities(
                                                new SimpleGrantedAuthority("SCOPE_read:snippets"),
                                                new SimpleGrantedAuthority(
                                                        "SCOPE_write:snippets")));
        if (input.has("body")) {
            JsonNode body = input.get("body");
            // Un texto se manda tal cual: así se puede probar un JSON mal armado.
            builder.contentType(MediaType.APPLICATION_JSON)
                    .content(body.isString() ? body.asString() : body.toString());
        }
        return builder;
    }
}
