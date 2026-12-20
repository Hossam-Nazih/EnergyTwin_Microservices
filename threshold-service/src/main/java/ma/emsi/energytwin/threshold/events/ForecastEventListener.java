package ma.emsi.energytwin.threshold.events;

import ma.emsi.energytwin.common.events.EventNames;
import ma.emsi.energytwin.common.events.ForecastCreated;
import ma.emsi.energytwin.threshold.service.AlertEvaluator;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "energytwin.events.enabled", havingValue = "true", matchIfMissing = true)
public class ForecastEventListener {

    private final AlertEvaluator evaluator;

    public ForecastEventListener(AlertEvaluator evaluator) {
        this.evaluator = evaluator;
    }

    @RabbitListener(queues = EventNames.Q_THRESHOLD_FORECASTS)
    public void onForecastCreated(ForecastCreated event) {
        evaluator.evaluate(event);
    }
}

