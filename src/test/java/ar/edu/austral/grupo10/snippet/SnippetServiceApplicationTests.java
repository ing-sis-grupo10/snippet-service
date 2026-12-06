package ar.edu.austral.grupo10.snippet;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"AUTH0_DOMAIN=test.example.com", "AUTH0_AUDIENCE=https://test-api"})
class SnippetServiceApplicationTests {

    @Test
    void contextLoads() {}
}
