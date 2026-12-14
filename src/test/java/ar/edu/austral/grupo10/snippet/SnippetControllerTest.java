package ar.edu.austral.grupo10.snippet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ar.edu.austral.grupo10.snippet.client.AssetClient;
import ar.edu.austral.grupo10.snippet.client.LanguageClient;
import ar.edu.austral.grupo10.snippet.client.Languages;
import ar.edu.austral.grupo10.snippet.client.PermissionClient;
import ar.edu.austral.grupo10.snippet.client.Role;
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

// Lo que se verifica mirando qué se les pidió a los otros servicios. Los errores, permisos y
// consultas están en SnippetControllerCasesTest.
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
        when(printScript.lint(anyString(), anyString(), any())).thenReturn(List.of());
    }

    // Un token falso con el sub y los permisos que tendría el de Auth0.
    private static RequestPostProcessor ana() {
        return jwt().jwt(j -> j.subject(ANA))
                .authorities(
                        new SimpleGrantedAuthority("SCOPE_read:snippets"),
                        new SimpleGrantedAuthority("SCOPE_write:snippets"));
    }

    private static MockHttpServletRequestBuilder json(
            MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private UUID createSnippet() throws Exception {
        String response =
                mvc.perform(json(post("/snippets"), BODY).with(ana()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(response, "$.id"));
        when(permissions.roleOf(ANA, id)).thenReturn(Optional.of(Role.OWNER));
        return id;
    }

    private UUID contentOf(UUID id) {
        return repository.findById(id).orElseThrow().getContentId();
    }

    @Test
    void createsValidSnippetAsOwner() throws Exception {
        mvc.perform(json(post("/snippets"), BODY).with(ana()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerId").value(ANA))
                .andExpect(jsonPath("$.role").value("OWNER"))
                .andExpect(jsonPath("$.lintStatus").value("VALID"))
                .andExpect(jsonPath("$.content").value("println(1);"));
        verify(permissions).grant(eq(ANA), any(UUID.class), eq(Role.OWNER));
        verify(assets).put(any(UUID.class), eq("println(1);"));
    }

    @Test
    void ownerCanUpdate() throws Exception {
        UUID id = createSnippet();
        String body = "{\"name\":\"Nuevo\",\"version\":\"1.0\",\"content\":\"println(2);\"}";
        mvc.perform(json(put("/snippets/{id}", id), body).with(ana()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Nuevo"))
                .andExpect(jsonPath("$.content").value("println(2);"));
        verify(assets).put(contentOf(id), "println(2);");
    }

    @Test
    void updateCanChangeTheLanguage() throws Exception {
        UUID id = createSnippet();
        LanguageClient python = mock(LanguageClient.class);
        when(languages.get("python")).thenReturn(python);
        when(python.language()).thenReturn("python");
        String body =
                "{\"name\":\"Hola\",\"language\":\"python\","
                        + "\"version\":\"3\",\"content\":\"print(1)\"}";
        mvc.perform(json(put("/snippets/{id}", id), body).with(ana()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("python"));
        verify(python).validate("print(1)", "3");
    }

    @Test
    void ownerCanDelete() throws Exception {
        UUID id = createSnippet();
        UUID contentId = contentOf(id);
        mvc.perform(delete("/snippets/{id}", id).with(ana())).andExpect(status().isNoContent());
        verify(assets).delete(contentId);
        verify(permissions).deleteBySnippet(id);
        assertThat(repository.existsById(id)).isFalse();
    }

    @Test
    void ownerSharesWithReadPermission() throws Exception {
        UUID id = createSnippet();
        when(assets.get(contentOf(id))).thenReturn("println(1);");
        String body = "{\"userId\":\"" + BETO + "\"}";
        mvc.perform(json(post("/snippets/{id}/share", id), body).with(ana()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("OWNER"));
        verify(permissions).grant(BETO, id, Role.READ);
    }
}
