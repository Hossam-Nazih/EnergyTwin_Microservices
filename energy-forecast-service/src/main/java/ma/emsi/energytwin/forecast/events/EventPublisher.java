package ma.emsi.energytwin.forecast.events;

import ma.emsi.energytwin.common.events.ForecastCreated;

public interface EventPublisher {
    void forecastCreated(ForecastCreated event);
}
