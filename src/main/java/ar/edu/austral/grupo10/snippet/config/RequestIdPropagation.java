package ar.edu.austral.grupo10.snippet.config;

import org.slf4j.MDC;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Manda el identificador del pedido en cada llamada a otro servicio: así los logs de todos se
// pueden buscar juntos.
@Configuration
public class RequestIdPropagation {

    @Bean
    public RestClientCustomizer requestIdCustomizer() {
        return builder ->
                builder.requestInterceptor(
                        (request, body, execution) -> {
                            String id = MDC.get(RequestIdFilter.MDC_KEY);
                            if (id != null) {
                                request.getHeaders().set(RequestIdFilter.HEADER, id);
                            }
                            return execution.execute(request, body);
                        });
    }
}
