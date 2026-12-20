package ma.emsi.energytwin.forecast;

import ma.emsi.energytwin.forecast.client.MeterClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** No meter-service instance registered (start-up, or the service is down): 503, not a crash. */
@SpringBootTest
@ActiveProfiles("test")
class MeterUnavailableTest {

    @Autowired MeterClient meter;

    @Test
    void unknownInstanceIsServiceUnavailable() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> meter.window(1, 72));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, e.getStatusCode());
    }
}
