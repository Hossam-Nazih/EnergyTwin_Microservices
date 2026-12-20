package ma.emsi.energytwin.threshold.repository;

import ma.emsi.energytwin.threshold.entity.Threshold;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ThresholdRepository extends JpaRepository<Threshold, Long> {

    List<Threshold> findByBuildingIdAndActiveTrue(String buildingId);

    List<Threshold> findByBuildingIdOrderByCreatedAtDesc(String buildingId);

    List<Threshold> findByBuildingIdAndActiveOrderByCreatedAtDesc(String buildingId, boolean active);

    List<Threshold> findByActiveOrderByCreatedAtDesc(boolean active);

    List<Threshold> findAllByOrderByCreatedAtDesc();

    boolean existsByBuildingIdAndNameIgnoreCase(String buildingId, String name);

    boolean existsByBuildingIdAndNameIgnoreCaseAndIdNot(String buildingId, String name, Long id);
}

