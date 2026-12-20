package ma.emsi.energytwin.meter.service;

import ma.emsi.energytwin.common.events.ObservationsImported;
import ma.emsi.energytwin.meter.entity.ImportJob;
import ma.emsi.energytwin.meter.events.EventPublisher;
import ma.emsi.energytwin.meter.repository.ImportJobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Publishes ObservationsImported; the job keeps the event's range until the broker accepts the message. */
@Component
public class ImportOutbox {

    private static final Logger log = LoggerFactory.getLogger(ImportOutbox.class);

    private final ImportJobRepository jobs;
    private final EventPublisher events;

    public ImportOutbox(ImportJobRepository jobs, EventPublisher events) {
        this.jobs = jobs;
        this.events = events;
    }

    public boolean publish(ImportJob job) {
        try {
            events.observationsImported(new ObservationsImported(
                    UUID.nameUUIDFromBytes(("import-" + job.getId()).getBytes(StandardCharsets.UTF_8)),
                    job.getId(), job.getBuildingId(), job.getEventFrom(), job.getEventTo(),
                    job.getRowsImported() + job.getRowsImputed(), job.getRowsImputed()));
        } catch (RuntimeException e) {
            log.warn("ObservationsImported for job {} not sent, will retry: {}", job.getId(), e.toString());
            return false;
        }
        job.eventSent();
        jobs.save(job);
        return true;
    }

    @Scheduled(fixedDelayString = "${energytwin.outbox.retry-ms:15000}")
    public void flush() {
        for (ImportJob job : jobs.findTop100ByEventFromNotNull()) {
            if (!publish(job)) return;
        }
    }
}
