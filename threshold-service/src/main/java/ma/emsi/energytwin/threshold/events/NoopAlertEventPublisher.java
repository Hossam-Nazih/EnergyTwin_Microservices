package ma.emsi.energytwin.threshold.events;

import ma.emsi.energytwin.common.events.AlertRaised;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** No broker (dev and tests): events are only logged. */
@Component
@ConditionalOnProperty(name = "energytwin.events.enabled", havingValue = "false")
public class NoopAlertEventPublisher implements AlertEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(NoopAlertEventPublisher.class);

    @Override
    public void alertRaised(AlertRaised event) {
        log.info("(events disabled) {}", event);
    }
}

