package ma.emsi.energytwin.meter.repository;

import ma.emsi.energytwin.meter.entity.Measurement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MeasurementRepository extends JpaRepository<Measurement, Long> {

    @Query("select m from Measurement m where m.buildingId = :b and m.ts >= :from and m.ts <= :to order by m.ts")
    Page<Measurement> findRange(@Param("b") Long buildingId, @Param("from") LocalDateTime from,
                                @Param("to") LocalDateTime to, Pageable pageable);

    @Query("select m.ts from Measurement m where m.buildingId = :b and m.ts >= :from and m.ts <= :to")
    List<LocalDateTime> timestampsBetween(@Param("b") Long buildingId, @Param("from") LocalDateTime from,
                                          @Param("to") LocalDateTime to);

    Optional<Measurement> findFirstByBuildingIdAndTsLessThanOrderByTsDesc(Long buildingId, LocalDateTime ts);

    List<Measurement> findByBuildingIdOrderByTsDesc(Long buildingId, Pageable pageable);

    long countByBuildingId(Long buildingId);

    long countByBuildingIdAndImputedTrue(Long buildingId);

    @Query("select min(m.ts) from Measurement m where m.buildingId = :b")
    LocalDateTime firstTs(@Param("b") Long buildingId);

    @Query("select max(m.ts) from Measurement m where m.buildingId = :b")
    LocalDateTime lastTs(@Param("b") Long buildingId);
}
