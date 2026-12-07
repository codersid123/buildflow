package com.buildflow.worker.messaging;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import com.buildflow.worker.config.RabbitConfig;

@Component
public class JobMessagePublisher {

    private final RabbitTemplate rabbitTemplate;

    public JobMessagePublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    // Goes to job.retry.queue, waits 10s, then returns to job.queue
    public void sendToRetry(Long jobId) {
        rabbitTemplate.convertAndSend(
                RabbitConfig.EXCHANGE, RabbitConfig.RETRY_ROUTING_KEY, jobId.toString());
    }

    // Goes to job.dlq and stays there
    public void sendToDeadLetter(Long jobId) {
        rabbitTemplate.convertAndSend(
                RabbitConfig.EXCHANGE, RabbitConfig.DEAD_LETTER_ROUTING_KEY, jobId.toString());
    }
}
