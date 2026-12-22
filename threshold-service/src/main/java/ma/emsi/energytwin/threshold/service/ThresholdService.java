package ma.emsi.energytwin.threshold.service;

import ma.emsi.energytwin.threshold.dto.Dtos.ThresholdDto;
import ma.emsi.energytwin.threshold.dto.Dtos.ThresholdRequest;
import ma.emsi.energytwin.threshold.entity.Threshold;
import ma.emsi.energytwin.threshold.repository.ThresholdRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class ThresholdService {

    private final ThresholdRepository repo;

    public ThresholdService(ThresholdRepository repo) {
        this.repo = repo;
    }

    @Transactional
    public ThresholdDto create(ThresholdRequest req, String userId) {
        String buildingId = req.buildingId().trim();
        String name = req.name().trim();
        if (repo.existsByBuildingIdAndNameIgnoreCase(buildingId, name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Threshold with this name already exists for building " + buildingId);
        }
        boolean active = req.active() == null || req.active();
        Threshold saved = repo.save(new Threshold(buildingId, name, req.value(), req.unit(), req.level(), active, userId));
        return toDto(saved);
    }

    /** A user sees only their own limits; an administrator sees all of them. */
    public List<ThresholdDto> list(String buildingId, Boolean active, String userId, boolean admin) {
        List<Threshold> items;
        boolean hasBuilding = buildingId != null && !buildingId.isBlank();
        if (hasBuilding && active != null) {
            items = repo.findByBuildingIdAndActiveOrderByCreatedAtDesc(buildingId.trim(), active);
        } else if (hasBuilding) {
            items = repo.findByBuildingIdOrderByCreatedAtDesc(buildingId.trim());
        } else if (active != null) {
            items = repo.findByActiveOrderByCreatedAtDesc(active);
        } else {
            items = repo.findAllByOrderByCreatedAtDesc();
        }
        return items.stream().filter(t -> admin || t.getCreatedBy().equals(userId)).map(ThresholdService::toDto).toList();
    }

    public ThresholdDto get(Long id, String userId, boolean admin) {
        return repo.findById(id).filter(t -> admin || t.getCreatedBy().equals(userId)).map(ThresholdService::toDto)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Threshold not found"));
    }

    @Transactional
    public ThresholdDto update(Long id, ThresholdRequest req, String userId) {
        Threshold existing = repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Threshold not found"));
        if (!existing.getCreatedBy().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only edit your own thresholds");
        }
        String buildingId = req.buildingId().trim();
        String name = req.name().trim();
        if (repo.existsByBuildingIdAndNameIgnoreCaseAndIdNot(buildingId, name, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Threshold with this name already exists for building " + buildingId);
        }
        boolean active = req.active() == null ? existing.isActive() : req.active();
        existing.update(buildingId, name, req.value(), req.unit(), req.level(), active);
        return toDto(repo.save(existing));
    }

    @Transactional
    public void delete(Long id, String userId) {
        Threshold existing = repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Threshold not found"));
        if (!existing.getCreatedBy().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only delete your own thresholds");
        }
        repo.delete(existing);
    }

    static ThresholdDto toDto(Threshold t) {
        return new ThresholdDto(
                t.getId(), t.getBuildingId(), t.getName(), t.getValue(),
                t.getUnit(), t.getLevel(), t.isActive(), t.getCreatedBy(), t.getCreatedAt());
    }
}

