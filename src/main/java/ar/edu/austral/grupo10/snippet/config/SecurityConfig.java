package ar.edu.austral.grupo10.snippet.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(
                        auth ->
                                auth.requestMatchers("/actuator/health/**")
                                        .permitAll()
                                        // El WebSocket controla el token en su primer mensaje:
                                        // el navegador no puede mandarlo en un header.
                                        .requestMatchers(HttpMethod.GET, "/snippets/*/run")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.GET,
                                                "/snippets/**",
                                                "/users/**",
                                                "/rules/**")
                                        .hasAuthority("SCOPE_read:snippets")
                                        .requestMatchers("/snippets/**", "/rules/**")
                                        .hasAuthority("SCOPE_write:snippets")
                                        .anyRequest()
                                        .authenticated())
                .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()));
        return http.build();
    }
}
