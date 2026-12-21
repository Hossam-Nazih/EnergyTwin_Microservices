package ma.emsi.energytwin.forecast;

import com.sun.net.httpserver.HttpServer;
import ma.emsi.energytwin.forecast.client.AiInferenceClient;
import ma.emsi.energytwin.forecast.dto.Dtos.AiRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** A failing ai-inference must really be tried 3 times before the caller gets 503. */
@SpringBootTest
@ActiveProfiles("test")
class AiRetryTest {

    static final AtomicInteger HITS = new AtomicInteger();
    static final HttpServer SERVER = start();

    static HttpServer start() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            s.createContext("/predict", x -> {
                HITS.incrementAndGet();
                x.sendResponseHeaders(500, -1);
                x.close();
            });
            s.start();
            return s;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void url(DynamicPropertyRegistry r) {
        r.add("energytwin.ai.url", () -> "http://localhost:" + SERVER.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        SERVER.stop(0);
    }

    @Autowired AiInferenceClient ai;

    @Test
    void threeAttemptsThen503() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> ai.predict(new AiRequest("B", "bigru_attention", List.of(), Map.of())));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, e.getStatusCode());
        assertEquals(3, HITS.get());
    }
}
