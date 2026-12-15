package ar.edu.austral.grupo10.snippet.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {

    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/algo");
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    // Devuelve el identificador que ven los logs mientras se atiende el pedido.
    private String idDuringRequest() throws Exception {
        AtomicReference<String> seen = new AtomicReference<>();
        new RequestIdFilter()
                .doFilter(
                        request,
                        response,
                        (req, res) -> seen.set(MDC.get(RequestIdFilter.MDC_KEY)));
        return seen.get();
    }

    @Test
    void createsAnIdWhenThereIsNone() throws Exception {
        String id = idDuringRequest();

        assertThat(id).isNotBlank().isEqualTo(response.getHeader(RequestIdFilter.HEADER));
    }

    @Test
    void keepsTheIdOfTheCaller() throws Exception {
        request.addHeader(RequestIdFilter.HEADER, "abc-123");

        assertThat(idDuringRequest()).isEqualTo("abc-123");
        assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo("abc-123");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "con espacios", "salto\nde linea"})
    void replacesAnInvalidId(String invalid) throws Exception {
        request.addHeader(RequestIdFilter.HEADER, invalid);

        assertThat(idDuringRequest()).isNotBlank().isNotEqualTo(invalid);
    }

    @Test
    void leavesNothingForTheNextRequest() throws Exception {
        idDuringRequest();

        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void ignoresHealthChecks() throws Exception {
        request.setRequestURI("/actuator/health/liveness");

        assertThat(idDuringRequest()).isNull();
    }
}
