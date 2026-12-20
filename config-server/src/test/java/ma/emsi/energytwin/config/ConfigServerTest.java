package ma.emsi.energytwin.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ConfigServerTest {

    @Autowired TestRestTemplate http;

    @Test
    void servesServiceAndDockerProfileFiles() {
        String body = http.getForObject("/energy-forecast-service/docker", String.class);
        assertTrue(body.contains("http://ai-inference:8000"), body);
        assertTrue(body.contains("energytwin.forecast.window"), body);
    }
}
