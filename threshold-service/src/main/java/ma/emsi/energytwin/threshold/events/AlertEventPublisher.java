package ma.emsi.energytwin.threshold.events;

import ma.emsi.energytwin.common.events.AlertRaised;

public interface AlertEventPublisher {
    void alertRaised(AlertRaised event);
}

