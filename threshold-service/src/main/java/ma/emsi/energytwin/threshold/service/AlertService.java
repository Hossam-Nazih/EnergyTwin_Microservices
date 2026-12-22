package ma.emsi.energytwin.threshold.service;

import ma.emsi.energytwin.threshold.dto.Dtos.AlertDto;
import ma.emsi.energytwin.threshold.entity.Alert;
import ma.emsi.energytwin.threshold.entity.AlertStatus;
import ma.emsi.energytwin.threshold.repository.AlertRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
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

    /** A user sees only the alerts of their own thresholds; an administrator sees all of them. */
    public Page<AlertDto> list(String buildingId, AlertStatus status, int page, int size, String userId, boolean admin) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                Sort.by(Sort.Direction.DESC, "raisedAt"));
        Specification<Alert> spec = (root, query, cb) -> cb.conjunction();
        if (!admin) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("ownerId"), userId));
        }
        if (buildingId != null && !buildingId.isBlank()) {
            String b = buildingId.trim();
            spec = spec.and((root, query, cb) -> cb.equal(root.get("buildingId"), b));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        return repo.findAll(spec, pageable).map(AlertService::toDto);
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

