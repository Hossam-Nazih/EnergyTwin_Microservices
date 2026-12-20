package ma.emsi.energytwin.meter.repository;

import ma.emsi.energytwin.meter.entity.ImportJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ImportJobRepository extends JpaRepository<ImportJob, UUID> {
    java.util.List<ImportJob> findTop100ByEventFromNotNull();
}
