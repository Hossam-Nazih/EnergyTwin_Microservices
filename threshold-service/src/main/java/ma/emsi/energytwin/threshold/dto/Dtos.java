package ma.emsi.energytwin.threshold.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import ma.emsi.energytwin.threshold.entity.AlertLevel;
import ma.emsi.energytwin.threshold.entity.AlertStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public final class Dtos {
    private Dtos() {}

    public record ThresholdRequest(
            @NotBlank @Size(max = 64) String buildingId,
            @NotBlank @Size(max = 120) String name,
            @NotNull @Positive Double value,
            @Size(max = 20) String unit,
            @NotNull AlertLevel level,
            Boolean active) {}

    public record ThresholdDto(
            Long id,
            String buildingId,
            String name,
            double value,
            String unit,
            AlertLevel level,
            boolean active,
            String createdBy,
            LocalDateTime createdAt) {}

    public record AlertDto(
            Long id,
            Long thresholdId,
            String buildingId,
            UUID forecastId,
            double predictedValue,
            double thresholdValue,
            LocalDateTime predictionFor,
            AlertLevel level,
            AlertStatus status,
            LocalDateTime raisedAt,
            String ackBy,
            LocalDateTime ackAt) {}
}

