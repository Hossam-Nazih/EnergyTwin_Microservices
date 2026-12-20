package ma.emsi.energytwin.meter.repository;

import ma.emsi.energytwin.meter.entity.Building;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BuildingRepository extends JpaRepository<Building, Long> {
    boolean existsByCode(String code);
}
