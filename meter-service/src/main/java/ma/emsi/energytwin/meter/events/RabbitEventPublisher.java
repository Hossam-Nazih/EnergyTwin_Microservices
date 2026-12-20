package ma.emsi.energytwin.meter.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.emsi.energytwin.common.events.EventNames;
import ma.emsi.energytwin.common.events.ObservationsImported;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

/** Publishes to the topic exchange energytwin.events (design section 2.9). Active unless energytwin.events.enabled=false. */
@Configuration
@ConditionalOnProperty(name = "energytwin.events.enabled", havingValue = "true", matchIfMissing = true)
public class RabbitEventPublisher {

    @Bean
    TopicExchange energytwinExchange() {
        return new TopicExchange(EventNames.EXCHANGE, true, false);
    }

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper mapper) {
        return new Jackson2JsonMessageConverter(mapper);
    }

    @Bean
    EventPublisher rabbitPublisher(RabbitTemplate template) {
        return event -> template.invoke(ops -> {
            ops.convertAndSend(EventNames.EXCHANGE, EventNames.RK_OBSERVATIONS_IMPORTED, event);
            ops.waitForConfirmsOrDie(5000);
            return true;
        });
    }
}
