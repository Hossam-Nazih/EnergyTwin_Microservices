package ma.emsi.energytwin.forecast.client;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import ma.emsi.energytwin.forecast.dto.Dtos.AiRequest;
import ma.emsi.energytwin.forecast.dto.Dtos.AiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

/**
 * Calls the Python ai-inference service with a timeout, up to 3 attempts (200 ms apart) and a circuit breaker.
 * 4xx answers (unknown building/model, window too short) are business errors: no retry, they do not open the breaker.
 */
@Component
public class AiInferenceClient {

    private static final Logger log = LoggerFactory.getLogger(AiInferenceClient.class);
    private final RestClient rest;

    public AiInferenceClient(@Value("${energytwin.ai.url}") String url,
                             @Value("${energytwin.ai.connect-timeout-ms}") int connectMs,
                             @Value("${energytwin.ai.read-timeout-ms}") int readMs) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofMillis(connectMs));
        f.setReadTimeout(Duration.ofMillis(readMs));
        this.rest = RestClient.builder().baseUrl(url).requestFactory(f).build();
    }

    // Retry wraps the circuit breaker, so the fallback must be on @Retry: on the inner annotation it would turn
    // the first failure into a 503 before any retry could happen
    @Retry(name = "ai", fallbackMethod = "rejected")
    @CircuitBreaker(name = "ai")
    public AiResponse predict(AiRequest req) {
        return rest.post().uri("/predict").body(req).retrieve()
                .onStatus(s -> s.is4xxClientError(), (rq, rs) -> {
                    if (rs.getStatusCode().value() == 404) {  // the AI only has models for the buildings it was trained on
                        throw new ClientRejectedException(422, "No trained model for building " + req.buildingId()
                                + ": a new building needs its own training first (see 'Known limits' in the README)");
                    }
                    throw new ClientRejectedException(rs.getStatusCode().value(), "ai-inference refused the request (" + rs.getStatusCode().value() + ")");
                })
                .body(AiResponse.class);
    }

    // --- fallbacks (most specific exception type wins)
    @SuppressWarnings("unused")
    private AiResponse rejected(AiRequest req, ClientRejectedException e) {
        throw new ResponseStatusException(HttpStatus.valueOf(e.getStatus()), e.getMessage());
    }

    @SuppressWarnings("unused")
    private AiResponse rejected(AiRequest req, Throwable t) {
        log.warn("ai-inference unavailable: {}", t.toString());
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "ai-inference unavailable");
    }
}
