package ma.emsi.energytwin.threshold.service;

import ma.emsi.energytwin.common.events.ForecastCreated;
import ma.emsi.energytwin.threshold.dto.Dtos.AlertDto;
import ma.emsi.energytwin.threshold.entity.Alert;
import ma.emsi.energytwin.threshold.entity.Threshold;
import ma.emsi.energytwin.threshold.repository.AlertRepository;
import ma.emsi.energytwin.threshold.repository.ThresholdRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AlertEvaluator {

    private static final Logger log = LoggerFactory.getLogger(AlertEvaluator.class);

    private final ThresholdRepository thresholdRepo;
    private final AlertRepository alertRepo;
    private final AlertOutbox outbox;
    private final SimpMessagingTemplate messaging;

    public AlertEvaluator(ThresholdRepository thresholdRepo,
                          AlertRepository alertRepo,
                          AlertOutbox outbox,
                          SimpMessagingTemplate messaging) {
        this.thresholdRepo = thresholdRepo;
        this.alertRepo = alertRepo;
        this.outbox = outbox;
        this.messaging = messaging;
    }

    public List<AlertDto> evaluate(ForecastCreated event) {
        List<Threshold> thresholds = thresholdRepo.findByBuildingIdAndActiveTrue(event.buildingId());
        if (thresholds.isEmpty()) {
            return List.of();
        }
        return thresholds.stream()
                .filter(t -> sameUnit(event, t))
                .filter(t -> event.predictedValue() > t.getValue())
                .map(t -> createAlertIfAbsent(event, t))
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /** A limit in kW must never be compared with a prediction in Wh: a limit with another unit is ignored. */
    private static boolean sameUnit(ForecastCreated event, Threshold t) {
        String a = event.unit() == null ? "" : event.unit().trim();
        String b = t.getUnit() == null ? "" : t.getUnit().trim();
        if (a.isEmpty() || b.isEmpty() || a.equalsIgnoreCase(b)) {
            return true;
        }
        log.warn("Threshold {} ignored: its unit is {} but the forecast of building {} is in {}",
                t.getId(), b, event.buildingId(), a);
        return false;
    }

    private AlertDto createAlertIfAbsent(ForecastCreated event, Threshold threshold) {
        if (alertRepo.existsByForecastIdAndThresholdId(event.forecastId(), threshold.getId())) {
            log.debug("Alert already exists for forecast {} and threshold {}", event.forecastId(), threshold.getId());
            return null;
        }
        Alert saved;
        try {
            saved = alertRepo.save(new Alert(
                    threshold.getId(),
                    event.buildingId(),
                    event.forecastId(),
                    event.predictedValue(),
                    threshold.getValue(),
                    event.predictionFor(),
                    threshold.getLevel(),
                    threshold.getCreatedBy()));
        } catch (DataIntegrityViolationException duplicate) {
            log.debug("Concurrent duplicate alert ignored for forecast {} and threshold {}",
                    event.forecastId(), threshold.getId());
            return null;
        }

        outbox.publish(saved);

        AlertDto dto = AlertService.toDto(saved);
        messaging.convertAndSend("/topic/alerts", dto);
        messaging.convertAndSend("/topic/alerts/" + event.buildingId(), dto);  // admins
        if (saved.getOwnerId() != null) {
            messaging.convertAndSendToUser(saved.getOwnerId(), "/queue/alerts", dto);  // the owner of the threshold
        }
        return dto;
    }
}

