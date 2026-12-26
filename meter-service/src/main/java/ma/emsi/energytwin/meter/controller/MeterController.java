package ma.emsi.energytwin.meter.controller;

import jakarta.validation.Valid;
import ma.emsi.energytwin.meter.dto.Dtos.*;
import ma.emsi.energytwin.meter.service.MeterService;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RestController
public class MeterController {

    private final MeterService service;

    public MeterController(MeterService service) {
        this.service = service;
    }

    @PostMapping("/api/data/import")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ImportJobDto importCsv(@RequestParam Long buildingId, @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String unit) throws IOException {
        return service.startImport(buildingId, file.getOriginalFilename(), file.getBytes(), unit);
    }

    @GetMapping("/api/data/import/{jobId}")
    public ImportJobDto job(@PathVariable UUID jobId) {
        return service.job(jobId);
    }

    @GetMapping("/api/observations")
    public Page<ObservationDto> observations(@RequestParam Long buildingId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "100") int size) {
        return service.observations(buildingId, from, to, page, size);
    }

    @GetMapping("/api/observations/{id}")
    public ObservationDto observation(@PathVariable Long id) {
        return service.observation(id);
    }

    @GetMapping("/api/buildings")
    public List<BuildingDto> buildings() {
        return service.listBuildings();
    }

    @PostMapping("/api/buildings")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public BuildingDto createBuilding(@Valid @RequestBody BuildingRequest req, Authentication auth) {
        return service.createBuilding(req, UUID.fromString(auth.getName()));
    }

    @GetMapping("/api/buildings/{id}/quality")
    public QualityReportDto quality(@PathVariable Long id) {
        return service.quality(id);
    }

    @GetMapping("/internal/buildings/{id}/values")
    public List<ObservationDto> values(@PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return service.observations(id, from, to, 0, 1000).getContent();
    }

    /** Service-to-service only: the gateway never routes /internal/**. */
    @GetMapping("/internal/buildings/{id}/window")
    public WindowDto window(@PathVariable Long id, @RequestParam int w) {
        return service.window(id, w);
    }
}
