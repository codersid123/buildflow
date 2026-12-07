package com.buildflow.worker.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "build.exchange";
    public static final String JOB_ROUTING_KEY = "job.new";

    public static final String RETRY_QUEUE = "job.retry.queue";
    public static final String RETRY_ROUTING_KEY = "job.retry";

    public static final String DEAD_LETTER_QUEUE = "job.dlq";
    public static final String DEAD_LETTER_ROUTING_KEY = "job.dead";

    @Value("${worker.retry-delay-ms:10000}")
    private int retryDelayMs;

    @Bean
    public DirectExchange buildExchange() {
        return new DirectExchange(EXCHANGE);
    }

    // Waiting room: messages expire after retryDelayMs, then go back to job.queue
    @Bean
    public Queue retryQueue() {
        return QueueBuilder.durable(RETRY_QUEUE)
                .ttl(retryDelayMs)
                .deadLetterExchange(EXCHANGE)
                .deadLetterRoutingKey(JOB_ROUTING_KEY)
                .build();
    }

    // Graveyard: jobs that ran out of retries
    @Bean
    public Queue deadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    public Binding retryBinding() {
        return BindingBuilder.bind(retryQueue()).to(buildExchange()).with(RETRY_ROUTING_KEY);
    }

    @Bean
    public Binding deadLetterBinding() {
        return BindingBuilder.bind(deadLetterQueue()).to(buildExchange()).with(DEAD_LETTER_ROUTING_KEY);
    }
}
