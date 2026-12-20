package ma.emsi.energytwin.forecast.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.emsi.energytwin.common.events.EventNames;
import ma.emsi.energytwin.common.events.ForecastCreated;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ topology of the design (section 2.9): topic exchange energytwin.events, durable queues, each with a
 * dead-letter queue "<queue>.dlq" (reached through the default exchange after the 3 listener retries).
 * threshold.q.forecasts is declared here too, so no ForecastCreated is lost if threshold-service starts later;
 * declaring a queue twice with identical arguments is harmless (threshold-service must use the same arguments).
 */
@Configuration
@ConditionalOnProperty(name = "energytwin.events.enabled", havingValue = "true", matchIfMissing = true)
public class RabbitConfig {

    @Bean
    TopicExchange energytwinExchange() {
        return new TopicExchange(EventNames.EXCHANGE, true, false);
    }

    private static Queue durableWithDlq(String name) {
        return QueueBuilder.durable(name).deadLetterExchange("").deadLetterRoutingKey(name + EventNames.DLQ_SUFFIX).build();
    }

    @Bean Queue observationsQueue() { return durableWithDlq(EventNames.Q_FORECAST_OBSERVATIONS); }
    @Bean Queue observationsDlq() { return QueueBuilder.durable(EventNames.Q_FORECAST_OBSERVATIONS + EventNames.DLQ_SUFFIX).build(); }
    @Bean Queue alertsQueue() { return durableWithDlq(EventNames.Q_FORECAST_ALERTS); }
    @Bean Queue alertsDlq() { return QueueBuilder.durable(EventNames.Q_FORECAST_ALERTS + EventNames.DLQ_SUFFIX).build(); }
    @Bean Queue thresholdForecastsQueue() { return durableWithDlq(EventNames.Q_THRESHOLD_FORECASTS); }
    @Bean Queue thresholdForecastsDlq() { return QueueBuilder.durable(EventNames.Q_THRESHOLD_FORECASTS + EventNames.DLQ_SUFFIX).build(); }

    @Bean Binding bindObservations(TopicExchange x) { return BindingBuilder.bind(observationsQueue()).to(x).with(EventNames.RK_OBSERVATIONS_IMPORTED); }
    @Bean Binding bindAlerts(TopicExchange x) { return BindingBuilder.bind(alertsQueue()).to(x).with(EventNames.RK_ALERT_RAISED); }
    @Bean Binding bindForecasts(TopicExchange x) { return BindingBuilder.bind(thresholdForecastsQueue()).to(x).with(EventNames.RK_FORECAST_CREATED); }

    /** JSON messages; the payload type is inferred from the listener method, so producers need not share class names. */
    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper mapper) {
        Jackson2JsonMessageConverter c = new Jackson2JsonMessageConverter(mapper);
        DefaultJackson2JavaTypeMapper tm = new DefaultJackson2JavaTypeMapper();
        tm.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        tm.setTrustedPackages("ma.emsi.energytwin.common.events");
        c.setJavaTypeMapper(tm);
        return c;
    }

    @Bean
    EventPublisher rabbitPublisher(RabbitTemplate template) {
        return (ForecastCreated e) -> template.invoke(ops -> {
            ops.convertAndSend(EventNames.EXCHANGE, EventNames.RK_FORECAST_CREATED, e);
            ops.waitForConfirmsOrDie(5000);
            return true;
        });
    }
}
