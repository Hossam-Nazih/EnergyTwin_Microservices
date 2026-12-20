package ma.emsi.energytwin.meter.events;

import ma.emsi.energytwin.common.events.ObservationsImported;

public interface EventPublisher {
    void observationsImported(ObservationsImported event);
}
