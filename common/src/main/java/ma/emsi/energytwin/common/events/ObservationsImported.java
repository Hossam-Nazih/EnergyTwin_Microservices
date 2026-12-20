package ma.emsi.energytwin.common.events;

import java.time.LocalDateTime;
import java.util.UUID;

/** Producer: meter-service. Consumer: energy-forecast-service. */
public record ObservationsImported(UUID eventId, UUID importJobId, long buildingId,
                                   LocalDateTime from, LocalDateTime to, int rows, int imputedRows) {}
