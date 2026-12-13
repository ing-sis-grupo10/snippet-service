package ar.edu.austral.grupo10.snippet.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ar.edu.austral.grupo10.snippet.dto.UserResponse;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

// MockRestServiceServer hace de servidor falso: verifica qué pide cada cliente y le responde.
class ClientsTest {

    private static final UUID ID = UUID.fromString("6f1c2a9e-3b7d-4c1e-9a52-0d8e7f4b1c23");

    private MockRestServiceServer server;
    private RestClient.Builder builder;

    @BeforeEach
    void setUp() {
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
    }

    @Test
    void assetClientPutsGetsAndDeletes() {
        AssetClient client = new AssetClient(builder, "http://asset/v1/asset");
        String url = "http://asset/v1/asset/snippets/" + ID;
        server.expect(requestTo(url)).andExpect(method(HttpMethod.PUT)).andRespond(withSuccess());
        server.expect(requestTo(url))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("println(1);", MediaType.TEXT_PLAIN));
        server.expect(requestTo(url))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess());

        client.put(ID, "println(1);");
        assertThat(client.get(ID)).isEqualTo("println(1);");
        client.delete(ID);
        server.verify();
    }

    @Test
    void permissionClientTalksToPermissionService() {
        PermissionClient client = new PermissionClient(builder, "http://perm");
        server.expect(requestTo("http://perm/permissions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo("http://perm/permissions/check?userId=ana&snippetId=" + ID))
                .andRespond(withSuccess("{\"role\":\"READ\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://perm/permissions/check?userId=beto&snippetId=" + ID))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo("http://perm/permissions/snippets?userId=ana&relation=OWNED"))
                .andRespond(withSuccess("[\"" + ID + "\"]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://perm/permissions/snippets/" + ID))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        client.grant("ana", ID, Role.OWNER);
        assertThat(client.roleOf("ana", ID)).contains(Role.READ);
        assertThat(client.roleOf("beto", ID)).isEmpty();
        assertThat(client.snippetIds("ana", Relation.OWNED)).containsExactly(ID);
        client.deleteBySnippet(ID);
        server.verify();
    }

    @Test
    void printScriptClientValidatesAndLints() {
        PrintScriptClient client = new PrintScriptClient(builder, "http://ps");
        server.expect(requestTo("http://ps/validate"))
                .andRespond(withSuccess("{\"valid\":true}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://ps/validate"))
                .andRespond(
                        withStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                                .contentType(MediaType.APPLICATION_JSON)
                                .body(
                                        "{\"errors\":[{\"message\":\"Falta ;\","
                                                + "\"line\":1,\"column\":9}]}"));
        server.expect(requestTo("http://ps/validate"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));
        // Así responde printscript-service a /lint: el campo se llama "violations" en su API.
        server.expect(requestTo("http://ps/lint"))
                .andRespond(
                        withSuccess(
                                "{\"violations\":[{\"message\":\"camelCase\","
                                        + "\"line\":1,\"column\":5}]}",
                                MediaType.APPLICATION_JSON));

        assertThat(client.validate("println(1);", "1.1")).isEmpty();
        assertThat(client.validate("let x", "1.1"))
                .extracting(Diagnostic::column)
                .containsExactly(9);
        assertThatThrownBy(() -> client.validate("x", "9.9"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(client.lint("let my_var = 1;", "1.1")).hasSize(1);
        server.verify();
    }

    @Test
    void permissionClientSearchesUsers() {
        PermissionClient client = new PermissionClient(builder, "http://perm");
        server.expect(requestTo("http://perm/users?search=rol"))
                .andRespond(
                        withSuccess(
                                "[{\"id\":\"auth0|1\",\"email\":\"con-rol@snippet.test\"}]",
                                MediaType.APPLICATION_JSON));

        assertThat(client.searchUsers("rol"))
                .containsExactly(new UserResponse("auth0|1", "con-rol@snippet.test"));
        server.verify();
    }

    @Test
    void printScriptClientRunsTests() {
        PrintScriptClient client = new PrintScriptClient(builder, "http://ps");
        server.expect(requestTo("http://ps/test"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(
                        withSuccess(
                                "{\"passed\":true,\"outputs\":[\"1\"],\"error\":null}",
                                MediaType.APPLICATION_JSON));

        TestRunResult result =
                client.runTest("println(1);", "1.1", java.util.List.of(), java.util.List.of("1"));

        assertThat(result.passed()).isTrue();
        assertThat(result.outputs()).containsExactly("1");
        server.verify();
    }
}
