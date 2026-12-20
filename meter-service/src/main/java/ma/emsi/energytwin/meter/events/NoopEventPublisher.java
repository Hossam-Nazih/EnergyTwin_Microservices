package ma.emsi.energytwin.meter.events;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ma.emsi.energytwin.common.events.ObservationsImported;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Used when no broker is available (dev and tests): events are only logged. */
@Component
@ConditionalOnProperty(name = "energytwin.events.enabled", havingValue = "false")
public class NoopEventPublisher implements EventPublisher {
    private static final Logger log = LoggerFactory.getLogger(NoopEventPublisher.class);

    @Override
    public void observationsImported(ObservationsImported event) {
        log.info("(events disabled) {}", event);
    }
}
