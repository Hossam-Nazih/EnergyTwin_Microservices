package ma.emsi.energytwin.forecast;

import ma.emsi.energytwin.forecast.client.AiInferenceClient;
import ma.emsi.energytwin.forecast.dto.Dtos.AiRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** ai-inference is not running (nothing listens on port 1): the caller must get a clean 503, quickly. */
@SpringBootTest(properties = {"energytwin.ai.url=http://localhost:1"})
@ActiveProfiles("test")
class AiResilienceTest {

    @Autowired AiInferenceClient ai;

    @Test
    void outageBecomes503() {
        long t0 = System.currentTimeMillis();
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> ai.predict(new AiRequest("B", "bigru_attention", List.of("2024-01-01T00:00:00"), Map.of())));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, e.getStatusCode());
        assertEquals(true, System.currentTimeMillis() - t0 < 5000, "should fail fast");
    }
}
