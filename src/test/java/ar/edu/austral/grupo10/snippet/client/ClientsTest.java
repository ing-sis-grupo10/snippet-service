package ar.edu.austral.grupo10.snippet.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ar.edu.austral.grupo10.snippet.dto.UserResponse;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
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
    void aFileThatIsMissingIsNotTheSameAsAServiceThatIsDown() {
        AssetClient client = new AssetClient(builder, "http://asset");
        server.expect(anything()).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.get(ID)).isInstanceOf(ContentNotFoundException.class);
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
    void permissionClientSearchesUsers() {
        PermissionClient client = new PermissionClient(builder, "http://perm");
        server.expect(requestTo("http://perm/users?search=rol"))
                .andRespond(
                        withSuccess(
                                "[{\"id\":\"auth0|1\",\"name\":\"Rol\",\"email\":\"con-rol@snippet.test\"}]",
                                MediaType.APPLICATION_JSON));

        assertThat(client.searchUsers("rol"))
                .containsExactly(new UserResponse("auth0|1", "Rol", "con-rol@snippet.test"));
        server.verify();
    }

    @Test
    void permissionClientFindsSeveralUsersAtOnce() {
        PermissionClient client = new PermissionClient(builder, "http://perm");
        server.expect(requestTo("http://perm/users?ids=auth0%7C1,auth0%7C2"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(client.usersById(List.of("auth0|1", "auth0|2"))).isEmpty();
        server.verify();
    }

    @Test
    void anyFailureOfAnotherServiceIsUnavailable() {
        AssetClient assets = new AssetClient(builder, "http://asset");
        PermissionClient permissions = new PermissionClient(builder, "http://perm");
        server.expect(ExpectedCount.twice(), anything())
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        server.expect(ExpectedCount.twice(), anything())
                .andRespond(withException(new IOException("sin conexión")));

        // Si no se sabe el rol, no se puede responder como si no tuviera permiso.
        assertThatThrownBy(() -> permissions.roleOf("ana", ID))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessage("El servicio de permisos no está disponible");
        assertThatThrownBy(() -> assets.get(ID))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessage("El servicio de archivos no está disponible");
        assertThatThrownBy(() -> permissions.roleOf("ana", ID))
                .isInstanceOf(ServiceUnavailableException.class);
        assertThatThrownBy(() -> assets.put(ID, "x"))
                .isInstanceOf(ServiceUnavailableException.class);
    }
}
