package ma.emsi.energytwin.forecast.events;

import ma.emsi.energytwin.common.events.AlertRaised;
import ma.emsi.energytwin.common.events.EventNames;
import ma.emsi.energytwin.common.events.ObservationsImported;
import ma.emsi.energytwin.forecast.service.ForecastService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "energytwin.events.enabled", havingValue = "true", matchIfMissing = true)
public class EventListeners {

    private final ForecastService service;

    public EventListeners(ForecastService service) {
        this.service = service;
    }

    @RabbitListener(queues = EventNames.Q_FORECAST_OBSERVATIONS)
    public void onObservationsImported(ObservationsImported e) {
        service.fillActuals(e);
    }

    @RabbitListener(queues = EventNames.Q_FORECAST_ALERTS)
    public void onAlertRaised(AlertRaised e) {
        service.markAlert(e.forecastId());
    }
}
