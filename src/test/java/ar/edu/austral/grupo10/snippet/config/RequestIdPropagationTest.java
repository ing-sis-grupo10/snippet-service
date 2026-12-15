package ar.edu.austral.grupo10.snippet.config;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class RequestIdPropagationTest {

    private MockRestServiceServer server;
    private RestClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        new RequestIdPropagation().requestIdCustomizer().customize(builder);
        server = MockRestServiceServer.bindTo(builder).build();
        client = builder.build();
    }

    @AfterEach
    void clear() {
        MDC.clear();
    }

    @Test
    void sendsTheIdOfTheCurrentRequest() {
        MDC.put(RequestIdFilter.MDC_KEY, "abc-123");
        server.expect(requestTo("http://otro/algo"))
                .andExpect(header(RequestIdFilter.HEADER, "abc-123"))
                .andRespond(withSuccess());

        client.get().uri("http://otro/algo").retrieve().toBodilessEntity();

        server.verify();
    }

    @Test
    void sendsNothingOutsideARequest() {
        server.expect(requestTo("http://otro/algo"))
                .andExpect(headerDoesNotExist(RequestIdFilter.HEADER))
                .andRespond(withSuccess());

        client.get().uri("http://otro/algo").retrieve().toBodilessEntity();

        server.verify();
    }
}
