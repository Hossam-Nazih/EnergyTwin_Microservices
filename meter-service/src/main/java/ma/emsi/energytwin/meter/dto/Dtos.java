package ma.emsi.energytwin.meter.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Dtos {
    private Dtos() {}

    public record BuildingRequest(@NotBlank @Size(max = 10) String code, @NotBlank @Size(max = 80) String name,
                                  @Size(max = 40) String timezone, @Min(1) @Max(1440) int stepMinutes,
                                  @NotBlank @Size(max = 10) String unit) {}

    public record BuildingDto(Long id, String code, String name, String timezone, int stepMinutes, String unit) {}

    public record ObservationDto(Long id, Long buildingId, LocalDateTime ts, double value, boolean imputed) {}

    public record ImportJobDto(UUID jobId, Long buildingId, String filename, String status, int rowsTotal,
                               int rowsImported, int rowsImputed, String error) {}

    public record QualityReportDto(Long buildingId, long observations, long imputed, double imputedRatio,
                                   LocalDateTime firstTs, LocalDateTime lastTs) {}

    /** The last W observations of a building, oldest first: the input window of the forecaster. */
    public record WindowDto(Long buildingId, String code, int stepMinutes, String unit,
                            List<LocalDateTime> timestamps, List<Double> values,
                            Map<String, List<Double>> history) {}
}
