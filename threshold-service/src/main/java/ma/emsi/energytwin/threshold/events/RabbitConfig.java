package ma.emsi.energytwin.threshold.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.emsi.energytwin.common.events.AlertRaised;
import ma.emsi.energytwin.common.events.EventNames;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "energytwin.events.enabled", havingValue = "true", matchIfMissing = true)
public class RabbitConfig {

    @Bean
    TopicExchange energytwinExchange() {
        return new TopicExchange(EventNames.EXCHANGE, true, false);
    }

    private static Queue durableWithDlq(String name) {
        return QueueBuilder.durable(name)
                .deadLetterExchange("")
                .deadLetterRoutingKey(name + EventNames.DLQ_SUFFIX)
                .build();
    }

    @Bean
    Queue thresholdForecastsQueue() {
        return durableWithDlq(EventNames.Q_THRESHOLD_FORECASTS);
    }

    @Bean
    Queue thresholdForecastsDlq() {
        return QueueBuilder.durable(EventNames.Q_THRESHOLD_FORECASTS + EventNames.DLQ_SUFFIX).build();
    }

    @Bean
    Binding bindForecasts(TopicExchange exchange) {
        return BindingBuilder.bind(thresholdForecastsQueue()).to(exchange).with(EventNames.RK_FORECAST_CREATED);
    }

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper mapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(mapper);
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        typeMapper.setTrustedPackages("ma.emsi.energytwin.common.events");
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }

    @Bean
    AlertEventPublisher rabbitAlertPublisher(RabbitTemplate template) {
        // wait for the broker's confirmation: an exception keeps the event pending in AlertOutbox
        return (AlertRaised event) -> template.invoke(ops -> {
            ops.convertAndSend(EventNames.EXCHANGE, EventNames.RK_ALERT_RAISED, event);
            ops.waitForConfirmsOrDie(5000);
            return true;
        });
    }
}

