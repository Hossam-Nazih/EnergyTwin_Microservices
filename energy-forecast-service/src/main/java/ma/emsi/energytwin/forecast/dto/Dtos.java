package ma.emsi.energytwin.forecast.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Dtos {
    private Dtos() {}

    public record PredictionRequest(@NotNull Long buildingId, String model) {}

    public record CompareRequest(@NotNull Long buildingId, String modelA, String modelB) {}

    public record PredictionDto(UUID id, Long buildingId, String model, String modelVersion, LocalDateTime issuedAt,
                                LocalDateTime predictionFor, int horizonMinutes, double predictedValue, String unit,
                                double intervalLow, double intervalHigh, Double latencyMs, boolean alertRaised,
                                Double actualValue, Double absError) {}

    public record ComparisonDto(Long buildingId, PredictionDto a, PredictionDto b, double differenceAbs) {}

    public record ModelAccuracy(long n, double mae, double coverage) {}

    public record AccuracyDto(Long buildingId, long n, double mae, double rmse, double coverage, Map<String, ModelAccuracy> byModel) {}

    // ---- what meter-service returns (unknown fields ignored)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MeterWindow(Long buildingId, String code, int stepMinutes, String unit, List<LocalDateTime> timestamps,
                              List<Double> values, Map<String, List<Double>> history) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MeterObservation(LocalDateTime ts, double value) {}

    // ---- ai-inference contract (snake_case on the wire)
    public record AiRequest(@JsonProperty("building_id") String buildingId, String model, List<String> timestamps,
                            Map<String, List<Double>> history) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AiResponse(@JsonProperty("model_version") String modelVersion,
                             @JsonProperty("issued_at") LocalDateTime issuedAt,
                             @JsonProperty("prediction_for") LocalDateTime predictionFor,
                             @JsonProperty("horizon_minutes") int horizonMinutes,
                             @JsonProperty("predicted_consumption") double predictedConsumption,
                             String unit,
                             @JsonProperty("interval_90") List<Double> interval90,
                             @JsonProperty("alert") boolean alert,
                             @JsonProperty("latency_ms") Double latencyMs) {}
}
