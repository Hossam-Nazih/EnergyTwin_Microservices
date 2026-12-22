package ma.emsi.energytwin.threshold.repository;

import ma.emsi.energytwin.threshold.entity.Alert;
import ma.emsi.energytwin.threshold.entity.AlertStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

public interface AlertRepository extends JpaRepository<Alert, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Alert> {

    List<Alert> findTop100ByEventPendingTrueOrderByIdAsc();

    /** Updates the flag only, so it cannot overwrite a concurrent acknowledgement. */
    @Transactional
    @Modifying
    @Query("update Alert a set a.eventPending = false where a.id = ?1")
    void markEventSent(Long id);

    boolean existsByForecastIdAndThresholdId(UUID forecastId, Long thresholdId);

    Page<Alert> findByBuildingIdAndStatusOrderByRaisedAtDesc(String buildingId, AlertStatus status, Pageable pageable);

    Page<Alert> findByBuildingIdOrderByRaisedAtDesc(String buildingId, Pageable pageable);

    Page<Alert> findByStatusOrderByRaisedAtDesc(AlertStatus status, Pageable pageable);

    Page<Alert> findAllByOrderByRaisedAtDesc(Pageable pageable);
}

