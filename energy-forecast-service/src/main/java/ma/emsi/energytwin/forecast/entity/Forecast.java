package ma.emsi.energytwin.forecast.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "forecast")
public class Forecast {
    @Id
    private UUID id = UUID.randomUUID();
    @Column(name = "building_id", nullable = false)
    private Long buildingId;
    @Column(name = "model_slug", nullable = false, length = 20)
    private String modelSlug;
    @Column(name = "model_version", nullable = false, length = 40)
    private String modelVersion;
    @Column(name = "issued_at", nullable = false)
    private LocalDateTime issuedAt;
    @Column(name = "prediction_for", nullable = false)
    private LocalDateTime predictionFor;
    @Column(name = "horizon_minutes", nullable = false)
    private int horizonMinutes;
    @Column(name = "predicted_value", nullable = false)
    private double predictedValue;
    @Column(nullable = false, length = 10)
    private String unit;
    @Column(name = "interval_low", nullable = false)
    private double intervalLow;
    @Column(name = "interval_high", nullable = false)
    private double intervalHigh;
    @Column(name = "latency_ms")
    private Double latencyMs;
    @Column(name = "alert_raised", nullable = false)
    private boolean alertRaised;
    @Column(name = "actual_value")
    private Double actualValue;
    @Column(name = "abs_error")
    private Double absError;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "event_pending", nullable = false)
    private boolean eventPending;

    protected Forecast() {}

    public Forecast(Long buildingId, String modelSlug, String modelVersion, LocalDateTime issuedAt,
                    LocalDateTime predictionFor, int horizonMinutes, double predictedValue, String unit,
                    double intervalLow, double intervalHigh, Double latencyMs) {
        this.buildingId = buildingId;
        this.modelSlug = modelSlug;
        this.modelVersion = modelVersion;
        this.issuedAt = issuedAt;
        this.predictionFor = predictionFor;
        this.horizonMinutes = horizonMinutes;
        this.predictedValue = predictedValue;
        this.unit = unit;
        this.intervalLow = intervalLow;
        this.intervalHigh = intervalHigh;
        this.latencyMs = latencyMs;
    }

    public UUID getId() { return id; }
    public Long getBuildingId() { return buildingId; }
    public String getModelSlug() { return modelSlug; }
    public String getModelVersion() { return modelVersion; }
    public LocalDateTime getIssuedAt() { return issuedAt; }
    public LocalDateTime getPredictionFor() { return predictionFor; }
    public int getHorizonMinutes() { return horizonMinutes; }
    public double getPredictedValue() { return predictedValue; }
    public String getUnit() { return unit; }
    public double getIntervalLow() { return intervalLow; }
    public double getIntervalHigh() { return intervalHigh; }
    public Double getLatencyMs() { return latencyMs; }
    public boolean isAlertRaised() { return alertRaised; }
    public Double getActualValue() { return actualValue; }
    public Double getAbsError() { return absError; }

    public void markEventPending() { this.eventPending = true; }

    public void markAlertRaised() { this.alertRaised = true; }

    public void setActual(double actual) {
        this.actualValue = actual;
        this.absError = Math.abs(actual - predictedValue);
    }
}
