package ma.emsi.energytwin.common.events;

import java.time.LocalDateTime;
import java.util.UUID;

/** Producer: threshold-service. Consumer: energy-forecast-service. */
public record AlertRaised(UUID eventId, long alertId, UUID forecastId, String buildingId, String level,
                          double predictedValue, double thresholdValue, LocalDateTime raisedAt) {}
