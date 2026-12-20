package ma.emsi.energytwin.forecast.client;

import ma.emsi.energytwin.forecast.dto.Dtos.MeterObservation;
import ma.emsi.energytwin.forecast.dto.Dtos.MeterWindow;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

/** Calls meter-service (/internal endpoints, service to service, resolved through Eureka). */
@Component
public class MeterClient {

    private final RestClient rest;

    public MeterClient(@LoadBalanced RestClient.Builder lb, @Value("${energytwin.meter.url}") String baseUrl) {
        this.rest = lb.baseUrl(baseUrl).build();
    }

    public MeterWindow window(long buildingId, int w) {
        try {
            return rest.get().uri("/internal/buildings/{id}/window?w={w}", buildingId, w)
                    .retrieve()
                    .onStatus(s -> s.value() == 404 || s.value() == 422 || s.value() == 400, (req, res) -> {
                        throw new ResponseStatusException(HttpStatus.valueOf(res.getStatusCode().value()),
                                res.getStatusCode().value() == 404 ? "Building " + buildingId + " not found"
                                        : "Not enough observations for a window of " + w);
                    })
                    .body(MeterWindow.class);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (RuntimeException e) {   // includes "no instance registered yet" from the load balancer
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "meter-service unavailable");
        }
    }

    public List<MeterObservation> values(long buildingId, LocalDateTime from, LocalDateTime to) {
        return rest.get().uri("/internal/buildings/{id}/values?from={f}&to={t}", buildingId, from, to)
                .retrieve().body(new ParameterizedTypeReference<List<MeterObservation>>() {});
    }
}
