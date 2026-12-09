package com.fixforward.quotation.service;

import com.fixforward.quotation.domain.QuotationOutboxEvent;
import com.fixforward.quotation.repo.QuotationOutboxRepository;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(name = "quotation.outbox.publisher.enabled", havingValue = "true", matchIfMissing = true)
public class QuotationOutboxPublisher {
    public static final String EVENTS_EXCHANGE = "fixforward.events";
    private final QuotationOutboxRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final String routingKey;

    public QuotationOutboxPublisher(QuotationOutboxRepository repository, RabbitTemplate rabbitTemplate,
            @Value("${quotation.outbox.routing-key:quotation.accepted.v1}") String routingKey) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
        this.routingKey = routingKey;
    }

    @Scheduled(fixedDelayString = "${quotation.outbox.publisher.delay-ms:1000}")
    @Transactional
    public void publishPending() {
        for (QuotationOutboxEvent event : repository.findTop100ByPublishedAtIsNullOrderByOccurredAtAsc()) {
            if (!routingKey.equals(event.getRoutingKey())) {
                event.recordFailure("Unsupported outbox routing key: " + event.getRoutingKey());
                continue;
            }
            try {
                CorrelationData correlation = new CorrelationData(event.getEventId().toString());
                rabbitTemplate.convertAndSend(EVENTS_EXCHANGE, event.getRoutingKey(), event.getPayload(), message -> {
                    message.getMessageProperties().setMessageId(event.getEventId().toString());
                    message.getMessageProperties().setContentType("application/json");
                    message.getMessageProperties().setDeliveryMode(org.springframework.amqp.core.MessageDeliveryMode.PERSISTENT);
                    return message;
                }, correlation);
                CorrelationData.Confirm confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
                if (!confirm.isAck()) {
                    throw new IllegalStateException("RabbitMQ did not confirm event: " + confirm.getReason());
                }
                if (correlation.getReturned() != null) {
                    throw new IllegalStateException("RabbitMQ returned unroutable quotation event");
                }
                event.markPublished();
            } catch (Exception exception) {
                event.recordFailure(exception.getMessage());
            }
        }
    }
}