package ma.emsi.energytwin.forecast.service;

import ma.emsi.energytwin.common.events.ObservationsImported;
import ma.emsi.energytwin.forecast.client.AiInferenceClient;
import ma.emsi.energytwin.forecast.client.MeterClient;
import ma.emsi.energytwin.forecast.dto.Dtos.*;
import ma.emsi.energytwin.forecast.entity.Forecast;
import ma.emsi.energytwin.forecast.repository.ForecastRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ForecastService {

    static final Set<String> MODELS = Set.of("tft", "wavenet", "bilstm_attention", "bigru_attention", "gru", "lstm");
    private static final Logger log = LoggerFactory.getLogger(ForecastService.class);

    private final MeterClient meter;
    private final AiInferenceClient ai;
    private final ForecastRepository repo;
    private final ForecastOutbox outbox;
    private final int window;
    private final int minWindow;

    public ForecastService(MeterClient meter, AiInferenceClient ai, ForecastRepository repo, ForecastOutbox outbox,
                           @Value("${energytwin.forecast.window}") int window,
                           @Value("${energytwin.forecast.min-window:169}") int minWindow) {
        this.meter = meter;
        this.ai = ai;
        this.repo = repo;
        this.outbox = outbox;
        this.window = window;
        this.minWindow = minWindow;
    }

    /** Predict the next step of a building with one model, archive it and announce it (ForecastCreated). */
    public PredictionDto predict(long buildingId, String model) {
        String m = checkModel(model == null ? "tft" : model);
        MeterWindow w = history(buildingId);
        Forecast forecast = run(buildingId, m, w);
        forecast.markEventPending();
        Forecast f = repo.save(forecast);
        outbox.publishSoon(f);
        return toDto(f);
    }

    /** Two models on exactly the same window. Archived (so accuracy can be compared later) but no event: no alert is raised. */
    public ComparisonDto compare(long buildingId, String modelA, String modelB) {
        String a = checkModel(modelA == null ? "tft" : modelA), b = checkModel(modelB == null ? "bigru_attention" : modelB);
        if (a.equals(b)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose two different models");
        MeterWindow w = history(buildingId);
        PredictionDto pa = toDto(repo.save(run(buildingId, a, w)));
        PredictionDto pb = toDto(repo.save(run(buildingId, b, w)));
        return new ComparisonDto(buildingId, pa, pb, Math.abs(pa.predictedValue() - pb.predictedValue()));
    }

    /**
     * The models need different amounts of history (one week of history, up to 1009 steps); ai-inference takes what each one needs from the
     * end. A building that has less can still be served by the models with a shorter window.
     */
    private MeterWindow history(long buildingId) {
        try {
            return meter.window(buildingId, window);
        } catch (ResponseStatusException e) {
            if (e.getStatusCode() != HttpStatus.UNPROCESSABLE_ENTITY) throw e;
            return meter.window(buildingId, minWindow);
        }
    }

    private Forecast run(long buildingId, String model, MeterWindow w) {
        AiResponse r = ai.predict(new AiRequest(w.code(), model, w.timestamps().stream().map(LocalDateTime::toString).toList(), w.history()));
        return new Forecast(buildingId, model, r.modelVersion(), r.issuedAt(), r.predictionFor(), r.horizonMinutes(),
                r.predictedConsumption(), r.unit() != null ? r.unit() : w.unit(), r.interval90().get(0), r.interval90().get(1),
                r.latencyMs());   // alertRaised is set only by threshold-service (AlertRaised)
    }

    public PredictionDto get(UUID id) {
        return repo.findById(id).map(ForecastService::toDto)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Prediction not found"));
    }

    public Page<PredictionDto> list(long buildingId, LocalDateTime from, LocalDateTime to, int page, int size) {
        LocalDateTime f = from == null ? LocalDateTime.of(1900, 1, 1, 0, 0) : from;
        LocalDateTime t = to == null ? LocalDateTime.of(2999, 1, 1, 0, 0) : to;
        return repo.findByBuildingIdAndPredictionForBetweenOrderByPredictionForDesc(buildingId, f, t,
                PageRequest.of(page, Math.min(Math.max(size, 1), 500))).map(ForecastService::toDto);
    }

    /** MAE and RMSE of the last n archived forecasts whose real value is already known, overall and per model. */
    public AccuracyDto accuracy(long buildingId, int n) {
        List<Forecast> fs = repo.findByBuildingIdAndActualValueIsNotNullOrderByPredictionForDesc(buildingId,
                PageRequest.of(0, Math.min(Math.max(n, 1), 5000)));
        double mae = fs.stream().mapToDouble(Forecast::getAbsError).average().orElse(Double.NaN);
        double rmse = Math.sqrt(fs.stream().mapToDouble(f -> f.getAbsError() * f.getAbsError()).average().orElse(Double.NaN));
        Map<String, ModelAccuracy> by = fs.stream().collect(Collectors.groupingBy(Forecast::getModelSlug, TreeMap::new,
                Collectors.collectingAndThen(Collectors.toList(), l ->
                        new ModelAccuracy(l.size(), l.stream().mapToDouble(Forecast::getAbsError).average().orElse(Double.NaN), coverage(l)))));
        return new AccuracyDto(buildingId, fs.size(), fs.isEmpty() ? 0 : mae, fs.isEmpty() ? 0 : rmse, coverage(fs), by);
    }

    /** Share of real values that fell inside the announced 90 % interval. */
    private static double coverage(List<Forecast> fs) {
        return fs.stream().mapToDouble(f -> f.getActualValue() >= f.getIntervalLow() && f.getActualValue() <= f.getIntervalHigh() ? 1 : 0)
                .average().orElse(0);
    }

    // ---- event handlers (idempotent: replaying a message gives the same state)

    /** New observations arrived: attach the real value to forecasts that were waiting for it. */
    public int fillActuals(ObservationsImported e) {
        List<Forecast> pending = repo.findByBuildingIdAndActualValueIsNullAndPredictionForBetween(e.buildingId(), e.from(), e.to());
        if (pending.isEmpty()) return 0;
        Map<LocalDateTime, Double> actual = meter.values(e.buildingId(), e.from(), e.to()).stream()
                .collect(Collectors.toMap(o -> o.ts(), o -> o.value(), (x, y) -> y));
        int n = 0;
        for (Forecast f : pending) {
            Double v = actual.get(f.getPredictionFor());
            if (v != null) {
                f.setActual(v);
                n++;
            }
        }
        repo.saveAll(pending);
        log.info("building {}: {} forecasts received their actual value", e.buildingId(), n);
        return n;
    }

    public void markAlert(UUID forecastId) {
        repo.findById(forecastId).ifPresent(f -> {
            f.markAlertRaised();
            repo.save(f);
        });
    }

    private static String checkModel(String model) {
        if (!MODELS.contains(model)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "model must be one of " + MODELS);
        return model;
    }

    static PredictionDto toDto(Forecast f) {
        return new PredictionDto(f.getId(), f.getBuildingId(), f.getModelSlug(), f.getModelVersion(), f.getIssuedAt(),
                f.getPredictionFor(), f.getHorizonMinutes(), f.getPredictedValue(), f.getUnit(), f.getIntervalLow(),
                f.getIntervalHigh(), f.getLatencyMs(), f.isAlertRaised(), f.getActualValue(), f.getAbsError());
    }
}
