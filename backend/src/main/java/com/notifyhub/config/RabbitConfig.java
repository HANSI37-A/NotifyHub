package com.notifyhub.config;

import com.notifyhub.notification.Channel;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topology:
 *   notifications.exchange  --email-->   notifications.email
 *                           --webhook--> notifications.webhook
 *   notifications.retry.<ms>ms  (exchange + queue per delay, TTL = delay)
 *        when the TTL expires the message is dead-lettered back to notifications.exchange
 *        with its ORIGINAL routing key, so it lands in the right channel queue again
 *   notifications.dlx --dead--> notifications.dlq   (retries exhausted)
 */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "notifications.exchange";
    public static final String EMAIL_QUEUE = "notifications.email";
    public static final String WEBHOOK_QUEUE = "notifications.webhook";

    public static final String RETRY_PREFIX = "notifications.retry.";

    public static final String DLX = "notifications.dlx";
    public static final String DLQ = "notifications.dlq";
    public static final String DEAD_ROUTING_KEY = "dead";

    /** Name used for both the retry exchange and the retry queue of one delay. */
    public static String retryName(Duration delay) {
        return RETRY_PREFIX + delay.toMillis() + "ms";
    }

    @Bean
    public DirectExchange notificationsExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue emailQueue() {
        return QueueBuilder.durable(EMAIL_QUEUE).build();
    }

    @Bean
    public Queue webhookQueue() {
        return QueueBuilder.durable(WEBHOOK_QUEUE).build();
    }

    @Bean
    public Binding emailBinding() {
        return BindingBuilder.bind(emailQueue()).to(notificationsExchange()).with(Channel.EMAIL.routingKey());
    }

    @Bean
    public Binding webhookBinding() {
        return BindingBuilder.bind(webhookQueue()).to(notificationsExchange()).with(Channel.WEBHOOK.routingKey());
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DLX, true, false);
    }

    @Bean
    public Queue deadLetterQueue() {
        return QueueBuilder.durable(DLQ).build();
    }

    @Bean
    public Binding deadLetterBinding() {
        return BindingBuilder.bind(deadLetterQueue()).to(deadLetterExchange()).with(DEAD_ROUTING_KEY);
    }

    /** One exchange and one TTL queue per configured retry delay. */
    @Bean
    public Declarables retryTopology(RetryProperties retryProperties) {
        List<Declarable> declarables = new ArrayList<>();
        List<Duration> delays = retryProperties.delays() == null ? List.of() : retryProperties.delays();
        for (Duration delay : delays.stream().distinct().toList()) {
            String name = retryName(delay);
            DirectExchange exchange = new DirectExchange(name, true, false);
            // No x-dead-letter-routing-key on purpose: RabbitMQ then keeps the original routing key.
            Queue queue = QueueBuilder.durable(name)
                    .ttl((int) delay.toMillis())
                    .deadLetterExchange(EXCHANGE)
                    .build();
            declarables.add(exchange);
            declarables.add(queue);
            for (Channel channel : Channel.values()) {
                if (channel.isSupported()) {
                    declarables.add(BindingBuilder.bind(queue).to(exchange).with(channel.routingKey()));
                }
            }
        }
        return new Declarables(declarables);
    }

    /** Sends and receives messages as JSON instead of Java serialization. */
    @Bean
    public MessageConverter messageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        typeMapper.setTrustedPackages("com.notifyhub.*");
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}
