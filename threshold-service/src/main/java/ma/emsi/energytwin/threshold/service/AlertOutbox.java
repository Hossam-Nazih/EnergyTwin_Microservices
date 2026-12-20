package ma.emsi.energytwin.threshold.service;

import ma.emsi.energytwin.common.events.AlertRaised;
import ma.emsi.energytwin.threshold.entity.Alert;
import ma.emsi.energytwin.threshold.events.AlertEventPublisher;
import ma.emsi.energytwin.threshold.repository.AlertRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Publishes AlertRaised for saved alerts. The alert row stays "pending" until the broker accepts the message,
 * so a broker outage delays the event instead of losing it. Delivery is at-least-once: the event id is derived
 * from the alert id so that consumers can recognise a repeat.
 */
@Component
public class AlertOutbox {

    private static final Logger log = LoggerFactory.getLogger(AlertOutbox.class);

    private final AlertRepository repo;
    private final AlertEventPublisher publisher;

    public AlertOutbox(AlertRepository repo, AlertEventPublisher publisher) {
        this.repo = repo;
        this.publisher = publisher;
    }

    public boolean publish(Alert a) {
        try {
            publisher.alertRaised(new AlertRaised(
                    UUID.nameUUIDFromBytes(("alert-" + a.getId()).getBytes(StandardCharsets.UTF_8)),
                    a.getId(), a.getForecastId(), a.getBuildingId(), a.getLevel().name(),
                    a.getPredictedValue(), a.getThresholdValue(), a.getRaisedAt()));
        } catch (RuntimeException e) {
            log.warn("AlertRaised for alert {} not sent, will retry: {}", a.getId(), e.toString());
            return false;
        }
        repo.markEventSent(a.getId());
        return true;
    }

    @Scheduled(fixedDelayString = "${energytwin.outbox.retry-ms:15000}")
    public void flush() {
        for (Alert a : repo.findTop100ByEventPendingTrueOrderByIdAsc()) {
            if (!publish(a)) return;   // broker still down: try again at the next run
        }
    }
}
