package ma.emsi.energytwin.forecast.repository;

import ma.emsi.energytwin.forecast.entity.Forecast;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface ForecastRepository extends JpaRepository<Forecast, UUID> {

    List<Forecast> findTop100ByEventPendingTrueOrderByCreatedAtAsc();

    /** Updates the flag only, so it cannot overwrite a concurrent "alert raised". */
    @Transactional
    @Modifying
    @Query("update Forecast f set f.eventPending = false where f.id = ?1")
    void markEventSent(UUID id);

    Page<Forecast> findByBuildingIdAndPredictionForBetweenOrderByPredictionForDesc(
            Long buildingId, LocalDateTime from, LocalDateTime to, Pageable pageable);

    List<Forecast> findByBuildingIdAndActualValueIsNullAndPredictionForBetween(
            Long buildingId, LocalDateTime from, LocalDateTime to);

    List<Forecast> findByBuildingIdAndActualValueIsNotNullOrderByPredictionForDesc(Long buildingId, Pageable pageable);
}
