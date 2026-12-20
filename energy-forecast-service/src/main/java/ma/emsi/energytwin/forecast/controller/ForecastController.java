package ma.emsi.energytwin.forecast.controller;

import jakarta.validation.Valid;
import ma.emsi.energytwin.forecast.dto.Dtos.*;
import ma.emsi.energytwin.forecast.service.ForecastService;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/predictions")
public class ForecastController {

    private final ForecastService service;

    public ForecastController(ForecastService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PredictionDto predict(@Valid @RequestBody PredictionRequest req) {
        return service.predict(req.buildingId(), req.model());
    }

    @PostMapping("/compare")
    public ComparisonDto compare(@Valid @RequestBody CompareRequest req) {
        return service.compare(req.buildingId(), req.modelA(), req.modelB());
    }

    @GetMapping("/accuracy")
    public AccuracyDto accuracy(@RequestParam Long buildingId, @RequestParam(defaultValue = "100") int window) {
        return service.accuracy(buildingId, window);
    }

    @GetMapping("/{id}")
    public PredictionDto get(@PathVariable UUID id) {
        return service.get(id);
    }

    @GetMapping
    public Page<PredictionDto> list(@RequestParam Long buildingId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return service.list(buildingId, from, to, page, size);
    }
}
