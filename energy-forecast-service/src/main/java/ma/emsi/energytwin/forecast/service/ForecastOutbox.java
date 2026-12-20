package ma.emsi.energytwin.forecast.service;

import jakarta.annotation.PreDestroy;
import ma.emsi.energytwin.common.events.ForecastCreated;
import ma.emsi.energytwin.forecast.entity.Forecast;
import ma.emsi.energytwin.forecast.events.EventPublisher;
import ma.emsi.energytwin.forecast.repository.ForecastRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.*;

/** Publishes ForecastCreated; an archived forecast stays "pending" until the broker accepts the message. */
@Component
public class ForecastOutbox {

    private static final Logger log = LoggerFactory.getLogger(ForecastOutbox.class);

    private final ForecastRepository repo;
    private final EventPublisher events;

    public ForecastOutbox(ForecastRepository repo, EventPublisher events) {
        this.repo = repo;
        this.events = events;
    }

    // one background sender; if its queue is full the forecast simply waits for the next flush()
    private final ExecutorService sender = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(100), new ThreadPoolExecutor.DiscardPolicy());

    /** Never makes the HTTP caller wait for the broker (connecting to a dead one can take a minute). */
    public void publishSoon(Forecast f) {
        sender.execute(() -> publish(f));
    }

    @PreDestroy
    void stop() {
        sender.shutdown();
    }

    public boolean publish(Forecast f) {
        try {
            events.forecastCreated(new ForecastCreated(
                    UUID.nameUUIDFromBytes(("forecast-" + f.getId()).getBytes(StandardCharsets.UTF_8)),
                    f.getId(), String.valueOf(f.getBuildingId()), f.getPredictionFor(), f.getPredictedValue(),
                    f.getUnit(), f.getIntervalLow(), f.getIntervalHigh(), f.getModelVersion()));
        } catch (RuntimeException e) {
            log.warn("ForecastCreated for {} not sent, will retry: {}", f.getId(), e.toString());
            return false;
        }
        repo.markEventSent(f.getId());
        return true;
    }

    @Scheduled(fixedDelayString = "${energytwin.outbox.retry-ms:15000}")
    public void flush() {
        for (Forecast f : repo.findTop100ByEventPendingTrueOrderByCreatedAtAsc()) {
            if (!publish(f)) return;
        }
    }
}
