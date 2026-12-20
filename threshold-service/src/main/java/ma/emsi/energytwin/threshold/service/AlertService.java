package ma.emsi.energytwin.threshold.service;

import ma.emsi.energytwin.threshold.dto.Dtos.AlertDto;
import ma.emsi.energytwin.threshold.entity.Alert;
import ma.emsi.energytwin.threshold.entity.AlertStatus;
import ma.emsi.energytwin.threshold.repository.AlertRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AlertService {

    private final AlertRepository repo;

    public AlertService(AlertRepository repo) {
        this.repo = repo;
    }

    public Page<AlertDto> list(String buildingId, AlertStatus status, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200));
        boolean hasBuilding = buildingId != null && !buildingId.isBlank();
        Page<Alert> alerts;
        if (hasBuilding && status != null) {
            alerts = repo.findByBuildingIdAndStatusOrderByRaisedAtDesc(buildingId.trim(), status, pageable);
        } else if (hasBuilding) {
            alerts = repo.findByBuildingIdOrderByRaisedAtDesc(buildingId.trim(), pageable);
        } else if (status != null) {
            alerts = repo.findByStatusOrderByRaisedAtDesc(status, pageable);
        } else {
            alerts = repo.findAllByOrderByRaisedAtDesc(pageable);
        }
        return alerts.map(AlertService::toDto);
    }

    @Transactional
    public AlertDto acknowledge(Long id, String userId, boolean admin) {
        Alert alert = repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Alert not found"));
        if (!admin && !userId.equals(alert.getOwnerId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only acknowledge alerts of your own thresholds");
        }
        if (alert.getStatus() != AlertStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Alert is already " + alert.getStatus());
        }
        alert.acknowledge(userId);
        return toDto(repo.save(alert));
    }

    static AlertDto toDto(Alert a) {
        return new AlertDto(
                a.getId(), a.getThresholdId(), a.getBuildingId(), a.getForecastId(),
                a.getPredictedValue(), a.getThresholdValue(), a.getPredictionFor(),
                a.getLevel(), a.getStatus(), a.getRaisedAt(), a.getAckBy(), a.getAckAt());
    }
}

