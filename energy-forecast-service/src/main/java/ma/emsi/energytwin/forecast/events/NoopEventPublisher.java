package ma.emsi.energytwin.forecast.events;

import ma.emsi.energytwin.common.events.ForecastCreated;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** No broker (dev and tests): events are only logged. */
@Component
@ConditionalOnProperty(name = "energytwin.events.enabled", havingValue = "false")
public class NoopEventPublisher implements EventPublisher {
    private static final Logger log = LoggerFactory.getLogger(NoopEventPublisher.class);

    @Override
    public void forecastCreated(ForecastCreated event) {
        log.info("(events disabled) {}", event);
    }
}
