package ar.edu.austral.grupo10.snippet.controller;

import ar.edu.austral.grupo10.snippet.dto.UserResponse;
import ar.edu.austral.grupo10.snippet.service.SnippetService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Buscador de usuarios para compartir: la búsqueda real la hace permission-service con Auth0.
@RestController
@RequestMapping("/users")
public class UserController {

    private final SnippetService service;

    public UserController(SnippetService service) {
        this.service = service;
    }

    @GetMapping
    public List<UserResponse> search(
            @AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "") String search) {
        return service.searchUsers(jwt.getSubject(), search);
    }
}
