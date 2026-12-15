package ar.edu.austral.grupo10.snippet.live;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.stereotype.Component;

// Un navegador no puede mandar el header Authorization al abrir un WebSocket: el token llega en el
// primer mensaje y se controla acá, con el mismo decoder y el mismo permiso que en HTTP.
@Component
class LiveUser {

    private final JwtDecoder decoder;
    private final JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();

    LiveUser(JwtDecoder decoder) {
        this.decoder = decoder;
    }

    String authenticate(String token) {
        Jwt jwt = decode(token);
        boolean canRead =
                authorities.convert(jwt).stream()
                        .anyMatch(a -> "SCOPE_read:snippets".equals(a.getAuthority()));
        if (!canRead) {
            throw new NotAuthenticatedException(null);
        }
        return jwt.getSubject();
    }

    private Jwt decode(String token) {
        if (token == null || token.isBlank()) {
            throw new NotAuthenticatedException(null);
        }
        try {
            return decoder.decode(token);
        } catch (JwtException e) {
            throw new NotAuthenticatedException(e);
        }
    }
}
