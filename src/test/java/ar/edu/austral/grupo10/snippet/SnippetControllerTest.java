package ar.edu.austral.grupo10.snippet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.Diagnostic;
import ar.edu.austral.grupo10.snippet.client.InvalidCodeException;
import ar.edu.austral.grupo10.snippet.client.LanguageClient;
import ar.edu.austral.grupo10.snippet.client.LanguageInfo;
import ar.edu.austral.grupo10.snippet.client.LanguageRequestException;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.Relation;
import ar.edu.austral.grupo10.snippet.client.Role;
import ar.edu.austral.grupo10.snippet.client.ServiceUnavailableException;
import ar.edu.austral.grupo10.snippet.dto.UserResponse;
import ar.edu.austral.grupo10.snippet.repository.SnippetRepository;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

// Los otros servicios se reemplazan por mocks: acá se prueba solo snippet-service.
@SpringBootTest(properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
@AutoConfigureMockMvc
class SnippetControllerTest {

    private static final String ANA = "auth0|ana";
    private static final String BETO = "auth0|beto";
    private static final String BODY =
            "{\"name\":\"Hola\",\"description\":\"Saluda\",\"language\":\"printscript\","
                    + "\"version\":\"1.1\",\"content\":\"println(1);\"}";

    @Autowired private MockMvc mvc;
    @Autowired private SnippetRepository repository;

    @MockitoBean private AssetClient assets;
    @MockitoBean private PermissionClient permissions;
    @MockitoBean private Languages languages;

    private final LanguageClient printScript = mock(LanguageClient.class);

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        when(languages.get("printscript")).thenReturn(printScript);
        when(printScript.language()).thenReturn("printscript");
        when(printScript.lint(anyString(), anyString())).thenReturn(List.of());
    }

    // Un token falso con el sub y los permisos que tendría el de Auth0.
    private static RequestPostProcessor user(String sub) {
        return jwt().jwt(j -> j.subject(sub))
                .authorities(
                        new SimpleGrantedAuthority("SCOPE_read:snippets"),
                        new SimpleGrantedAuthority("SCOPE_write:snippets"));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request) {
        return request.contentType(MediaType.APPLICATION_JSON).content(BODY);
    }

    private UUID createAs(String sub) throws Exception {
        String response =
                mvc.perform(json(post("/snippets")).with(user(sub)))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(response, "$.id"));
        when(permissions.roleOf(sub, id)).thenReturn(Optional.of(Role.OWNER));
        return id;
    }

    @Test
    void withoutTokenIsUnauthorized() throws Exception {
        mvc.perform(get("/snippets")).andExpect(status().isUnauthorized());
    }

    @Test
    void withoutWriteScopeCannotCreate() throws Exception {
        mvc.perform(
                        json(post("/snippets"))
                                .with(
                                        jwt().authorities(
                                                        new SimpleGrantedAuthority(
                                                                "SCOPE_read:snippets"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void createsValidSnippetAsOwner() throws Exception {
        mvc.perform(json(post("/snippets")).with(user(ANA)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerId").value(ANA))
                .andExpect(jsonPath("$.role").value("OWNER"))
                .andExpect(jsonPath("$.lintStatus").value("VALID"))
                .andExpect(jsonPath("$.content").value("println(1);"));
        verify(permissions).grant(eq(ANA), any(UUID.class), eq(Role.OWNER));
        verify(assets).put(any(UUID.class), eq("println(1);"));
    }

    @Test
    void lintViolationsMakeItInvalid() throws Exception {
        when(printScript.lint(anyString(), anyString()))
                .thenReturn(
                        List.of(
                                new Diagnostic(
                                        "identifier_format", "Se esperaba camelCase", 1, 5)));
        mvc.perform(json(post("/snippets")).with(user(ANA)))
                .andExpect(jsonPath("$.lintStatus").value("INVALID"))
                .andExpect(jsonPath("$.violations[0].rule").value("identifier_format"))
                .andExpect(jsonPath("$.violations[0].column").value(5));
    }

    @Test
    void invalidSnippetIsNotSaved() throws Exception {
        doThrow(new InvalidCodeException(List.of(new Diagnostic(null, "Se esperaba ';'", 1, 12))))
                .when(printScript)
                .validate(anyString(), anyString());
        mvc.perform(json(post("/snippets")).with(user(ANA)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].line").value(1));
        assertThat(repository.count()).isZero();
    }

    @Test
    void unsupportedLanguageIsBadRequest() throws Exception {
        when(languages.get("python"))
                .thenThrow(new LanguageRequestException("Lenguaje no soportado: python"));
        mvc.perform(
                        post("/snippets")
                                .with(user(ANA))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"x\",\"language\":\"python\","
                                                + "\"version\":\"1\",\"content\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Lenguaje no soportado: python"));
    }

    @Test
    void languageDownIsServiceUnavailableAndSavesNothing() throws Exception {
        doThrow(new ServiceUnavailableException("printscript", new IllegalStateException()))
                .when(printScript)
                .validate(anyString(), anyString());
        mvc.perform(json(post("/snippets")).with(user(ANA)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(
                        jsonPath("$.message")
                                .value("El servicio de printscript no está disponible"));
        assertThat(repository.count()).isZero();
    }

    @Test
    void listsTheAvailableLanguages() throws Exception {
        when(languages.available())
                .thenReturn(List.of(new LanguageInfo("printscript", List.of("1.0", "1.1"), "1.1")));
        mvc.perform(get("/languages").with(user(ANA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].language").value("printscript"))
                .andExpect(jsonPath("$[0].versions[1]").value("1.1"))
                .andExpect(jsonPath("$[0].defaultVersion").value("1.1"));
        mvc.perform(get("/languages")).andExpect(status().isUnauthorized());
    }

    @Test
    void sharedUserCanReadButNotEdit() throws Exception {
        UUID id = createAs(ANA);
        when(permissions.roleOf(BETO, id)).thenReturn(Optional.of(Role.READ));
        when(assets.get(id)).thenReturn("println(1);");

        mvc.perform(get("/snippets/{id}", id).with(user(BETO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("READ"))
                .andExpect(jsonPath("$.content").value("println(1);"));
        mvc.perform(json(put("/snippets/{id}", id)).with(user(BETO)))
                .andExpect(status().isForbidden());
    }

    @Test
    void userWithoutPermissionGetsNotFound() throws Exception {
        UUID id = createAs(ANA);
        when(permissions.roleOf(BETO, id)).thenReturn(Optional.empty());
        mvc.perform(get("/snippets/{id}", id).with(user(BETO))).andExpect(status().isNotFound());
    }

    @Test
    void ownerCanUpdate() throws Exception {
        UUID id = createAs(ANA);
        mvc.perform(
                        put("/snippets/{id}", id)
                                .with(user(ANA))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Nuevo\",\"version\":\"1.0\","
                                                + "\"content\":\"println(2);\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Nuevo"))
                .andExpect(jsonPath("$.content").value("println(2);"));
        verify(assets).put(id, "println(2);");
    }

    @Test
    void updateCanChangeTheLanguage() throws Exception {
        UUID id = createAs(ANA);
        LanguageClient python = mock(LanguageClient.class);
        when(languages.get("python")).thenReturn(python);
        when(python.language()).thenReturn("python");
        mvc.perform(
                        put("/snippets/{id}", id)
                                .with(user(ANA))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Hola\",\"language\":\"python\","
                                                + "\"version\":\"3\",\"content\":\"print(1)\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("python"));
        verify(python).validate("print(1)", "3");
    }

    @Test
    void listFiltersAndPaginates() throws Exception {
        UUID first = createAs(ANA);
        UUID second = createAs(ANA);
        when(permissions.snippetIds(ANA, Relation.OWNED)).thenReturn(List.of(first, second));

        mvc.perform(get("/snippets").param("relation", "owned").with(user(ANA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].name").value("Hola"));
        mvc.perform(
                        get("/snippets")
                                .param("relation", "owned")
                                .param("name", "HOL")
                                .param("language", "printscript")
                                .param("valid", "false")
                                .with(user(ANA)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void listWithoutAccessibleSnippetsIsEmpty() throws Exception {
        when(permissions.snippetIds(BETO, Relation.ALL)).thenReturn(List.of());
        mvc.perform(get("/snippets").with(user(BETO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void ownerCanDelete() throws Exception {
        UUID id = createAs(ANA);
        mvc.perform(delete("/snippets/{id}", id).with(user(ANA))).andExpect(status().isNoContent());
        verify(assets).delete(id);
        verify(permissions).deleteBySnippet(id);
        assertThat(repository.existsById(id)).isFalse();
    }

    private static MockHttpServletRequestBuilder shareWith(UUID id, String userId) {
        return post("/snippets/{id}/share", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"" + userId + "\"}");
    }

    @Test
    void ownerSharesWithReadPermission() throws Exception {
        UUID id = createAs(ANA);
        when(assets.get(id)).thenReturn("println(1);");
        mvc.perform(shareWith(id, BETO).with(user(ANA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("OWNER"));
        verify(permissions).grant(BETO, id, Role.READ);
    }

    @Test
    void onlyTheOwnerCanShare() throws Exception {
        UUID id = createAs(ANA);
        when(permissions.roleOf(BETO, id)).thenReturn(Optional.of(Role.READ));
        mvc.perform(shareWith(id, "auth0|carla").with(user(BETO)))
                .andExpect(status().isForbidden());
        verify(permissions, never()).grant("auth0|carla", id, Role.READ);
    }

    @Test
    void cannotShareWithYourself() throws Exception {
        UUID id = createAs(ANA);
        mvc.perform(shareWith(id, ANA).with(user(ANA))).andExpect(status().isBadRequest());
    }

    @Test
    void searchUsersLeavesOutTheCaller() throws Exception {
        when(permissions.searchUsers("snippet"))
                .thenReturn(
                        List.of(
                                new UserResponse(ANA, "ana@snippet.test"),
                                new UserResponse(BETO, "beto@snippet.test")));
        mvc.perform(get("/users").param("search", "snippet").with(user(ANA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].email").value("beto@snippet.test"));
    }

    @Test
    void failedCreationLeavesNothingBehind() {
        doThrow(new IllegalStateException("permission caido"))
                .when(permissions)
                .grant(anyString(), any(UUID.class), any(Role.class));

        assertThatThrownBy(() -> mvc.perform(json(post("/snippets")).with(user(ANA))))
                .hasRootCauseMessage("permission caido");

        assertThat(repository.count()).isZero();
        verify(assets).delete(any(UUID.class));
        verify(permissions).deleteBySnippet(any(UUID.class));
    }

    @Test
    void failedCleanupDoesNotHideTheOriginalError() {
        doThrow(new IllegalStateException("permission caido"))
                .when(permissions)
                .grant(anyString(), any(UUID.class), any(Role.class));
        doThrow(new IllegalStateException("tampoco se pudo limpiar"))
                .when(permissions)
                .deleteBySnippet(any(UUID.class));

        assertThatThrownBy(() -> mvc.perform(json(post("/snippets")).with(user(ANA))))
                .hasRootCauseMessage("permission caido");

        verify(assets).delete(any(UUID.class));
    }
}
