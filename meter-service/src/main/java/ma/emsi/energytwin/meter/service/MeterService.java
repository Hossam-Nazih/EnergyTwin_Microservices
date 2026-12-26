package ma.emsi.energytwin.meter.service;

import ma.emsi.energytwin.meter.dto.Dtos.*;
import ma.emsi.energytwin.meter.entity.Building;
import ma.emsi.energytwin.meter.entity.ImportJob;
import ma.emsi.energytwin.meter.entity.Measurement;
import ma.emsi.energytwin.meter.repository.BuildingRepository;
import ma.emsi.energytwin.meter.repository.ImportJobRepository;
import ma.emsi.energytwin.meter.repository.MeasurementRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class MeterService {

    private final BuildingRepository buildings;
    private final MeasurementRepository measurements;
    private final ImportJobRepository jobs;
    private final ImportService importer;

    public MeterService(BuildingRepository buildings, MeasurementRepository measurements, ImportJobRepository jobs,
                        ImportService importer) {
        this.buildings = buildings;
        this.measurements = measurements;
        this.jobs = jobs;
        this.importer = importer;
    }

    // ---- buildings
    public List<BuildingDto> listBuildings() {
        return buildings.findAll().stream().map(MeterService::toDto).toList();
    }

    @Transactional
    public BuildingDto createBuilding(BuildingRequest r, UUID owner) {
        return toDto(buildings.save(new Building(r.code(), r.name(), r.timezone() == null ? "UTC" : r.timezone(),
                r.stepMinutes(), r.unit(), owner)));
    }

    /** What to multiply the file's consumption by to get the building's unit (Wh or kW). */
    static double unitFactor(String fileUnit, Building b) {
        if (fileUnit == null || fileUnit.equalsIgnoreCase(b.getUnit())) return 1.0;
        double whPerKw = 1000.0 * b.getStepMinutes() / 60.0;
        if (fileUnit.equalsIgnoreCase("kW") && b.getUnit().equalsIgnoreCase("Wh")) return whPerKw;
        if (fileUnit.equalsIgnoreCase("Wh") && b.getUnit().equalsIgnoreCase("kW")) return 1.0 / whPerKw;
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unit must be Wh or kW");
    }

    Building building(Long id) {
        return buildings.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Building " + id + " not found"));
    }

    // ---- import
    @Transactional
    public ImportJobDto startImport(Long buildingId, String filename, byte[] content, String unit) {
        double factor = unitFactor(unit, building(buildingId));
        if (content == null || content.length == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empty file");
        ImportJob job = jobs.saveAndFlush(new ImportJob(buildingId, filename == null ? "upload.csv" : filename));
        // run after the job row is committed so the async worker can see it
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override public void afterCommit() { importer.runImport(job.getId(), content, factor); }
                });
        return toDto(job);
    }

    public ImportJobDto job(UUID id) {
        return jobs.findById(id).map(MeterService::toDto)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Import job not found"));
    }

    // ---- observations
    public Page<ObservationDto> observations(Long buildingId, LocalDateTime from, LocalDateTime to, int page, int size) {
        building(buildingId);
        LocalDateTime f = from == null ? LocalDateTime.of(1900, 1, 1, 0, 0) : from;
        LocalDateTime t = to == null ? LocalDateTime.of(2999, 1, 1, 0, 0) : to;
        if (f.isAfter(t)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "'from' is after 'to'");
        Pageable p = PageRequest.of(page, Math.min(Math.max(size, 1), 1000));
        return measurements.findRange(buildingId, f, t, p).map(MeterService::toDto);
    }

    public ObservationDto observation(Long id) {
        return measurements.findById(id).map(MeterService::toDto)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Observation not found"));
    }

    public QualityReportDto quality(Long buildingId) {
        building(buildingId);
        long n = measurements.countByBuildingId(buildingId);
        long imp = measurements.countByBuildingIdAndImputedTrue(buildingId);
        return new QualityReportDto(buildingId, n, imp, n == 0 ? 0.0 : (double) imp / n,
                measurements.firstTs(buildingId), measurements.lastTs(buildingId));
    }

    /** Last w observations, oldest first. 422 if the building does not have w observations yet. */
    public WindowDto window(Long buildingId, int w) {
        Building b = building(buildingId);
        if (w < 1 || w > 5000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "w must be between 1 and 5000");
        List<Measurement> last = new ArrayList<>(measurements.findByBuildingIdOrderByTsDesc(buildingId, PageRequest.of(0, w)));
        if (last.size() < w) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Only " + last.size() + " observations available, " + w + " required");
        }
        Collections.reverse(last);
        Map<String, List<Double>> history = new LinkedHashMap<>();
        for (Measurement m : last) {
            Map<String, Double> cols = ImportService.readExtra(m.getExtra());
            if (cols.isEmpty()) cols = Map.of("value", m.getTargetValue());
            for (var e : cols.entrySet()) history.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(e.getValue());
        }
        // a column that is missing on some rows (file format changed) cannot be sent as a window
        history.values().removeIf(l -> l.size() != last.size());
        return new WindowDto(buildingId, b.getCode(), b.getStepMinutes(), b.getUnit(),
                last.stream().map(Measurement::getTs).toList(), last.stream().map(Measurement::getTargetValue).toList(), history);
    }

    private static BuildingDto toDto(Building b) {
        return new BuildingDto(b.getId(), b.getCode(), b.getName(), b.getTimezone(), b.getStepMinutes(), b.getUnit());
    }

    private static ObservationDto toDto(Measurement m) {
        return new ObservationDto(m.getId(), m.getBuildingId(), m.getTs(), m.getTargetValue(), m.isImputed());
    }

    private static ImportJobDto toDto(ImportJob j) {
        return new ImportJobDto(j.getId(), j.getBuildingId(), j.getFilename(), j.getStatus().name(), j.getRowsTotal(),
                j.getRowsImported(), j.getRowsImputed(), j.getErrorMessage());
    }
}
