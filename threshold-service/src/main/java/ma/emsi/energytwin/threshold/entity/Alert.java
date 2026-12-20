package ma.emsi.energytwin.threshold.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "alert")
public class Alert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "threshold_id", nullable = false)
    private Long thresholdId;

    @Column(name = "building_id", nullable = false, length = 64)
    private String buildingId;

    @Column(name = "forecast_id", nullable = false)
    private UUID forecastId;

    @Column(name = "predicted_value", nullable = false)
    private double predictedValue;

    @Column(name = "threshold_value", nullable = false)
    private double thresholdValue;

    @Column(name = "prediction_for", nullable = false)
    private LocalDateTime predictionFor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AlertLevel level;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AlertStatus status;

    @Column(name = "raised_at", nullable = false)
    private LocalDateTime raisedAt;

    @Column(name = "ack_by", length = 64)
    private String ackBy;

    @Column(name = "ack_at")
    private LocalDateTime ackAt;

    @Column(name = "owner_id", length = 64)
    private String ownerId;

    @Column(name = "event_pending", nullable = false)
    private boolean eventPending;

    protected Alert() {}

    public Alert(Long thresholdId, String buildingId, UUID forecastId, double predictedValue,
                 double thresholdValue, LocalDateTime predictionFor, AlertLevel level, String ownerId) {
        this.ownerId = ownerId;
        this.eventPending = true;
        this.thresholdId = thresholdId;
        this.buildingId = buildingId;
        this.forecastId = forecastId;
        this.predictedValue = predictedValue;
        this.thresholdValue = thresholdValue;
        this.predictionFor = predictionFor;
        this.level = level;
        this.status = AlertStatus.OPEN;
        this.raisedAt = LocalDateTime.now();
    }

    public void acknowledge(String userId) {
        this.status = AlertStatus.ACKNOWLEDGED;
        this.ackBy = userId;
        this.ackAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getOwnerId() { return ownerId; }
    public boolean isEventPending() { return eventPending; }
    public Long getThresholdId() { return thresholdId; }
    public String getBuildingId() { return buildingId; }
    public UUID getForecastId() { return forecastId; }
    public double getPredictedValue() { return predictedValue; }
    public double getThresholdValue() { return thresholdValue; }
    public LocalDateTime getPredictionFor() { return predictionFor; }
    public AlertLevel getLevel() { return level; }
    public AlertStatus getStatus() { return status; }
    public LocalDateTime getRaisedAt() { return raisedAt; }
    public String getAckBy() { return ackBy; }
    public LocalDateTime getAckAt() { return ackAt; }
}

