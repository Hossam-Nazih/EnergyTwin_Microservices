package ma.emsi.energytwin.common.events;

import java.time.LocalDateTime;
import java.util.UUID;

/** Producer: energy-forecast-service. Consumer: threshold-service. */
public record ForecastCreated(UUID eventId, UUID forecastId, String buildingId, LocalDateTime predictionFor,
                              double predictedValue, String unit, double intervalLow, double intervalHigh,
                              String modelVersion) {}
