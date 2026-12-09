package com.fixforward.quotation.service;

import com.fixforward.quotation.domain.QuotationOutboxEvent;
import com.fixforward.quotation.repo.QuotationOutboxRepository;
import com.fixforward.quotation.service.QuotationAiClient;
import com.fixforward.quotation.service.QuotationInternalServiceClient;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:quotation-outbox-it;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "spring.flyway.enabled=false",
        "spring.rabbitmq.host=${QUOTATION_TEST_RABBITMQ_HOST:localhost}",
        "spring.rabbitmq.port=${QUOTATION_TEST_RABBITMQ_PORT:5672}",
        "spring.rabbitmq.username=${QUOTATION_TEST_RABBITMQ_USERNAME:guest}",
        "spring.rabbitmq.password=${QUOTATION_TEST_RABBITMQ_PASSWORD:guest}",
        "spring.rabbitmq.dynamic=true",
        "spring.rabbitmq.publisher-confirm-type=correlated",
        "spring.rabbitmq.publisher-returns=true",
        "spring.rabbitmq.template.mandatory=true",
        "quotation.outbox.publisher.enabled=true",
        "quotation.outbox.publisher.delay-ms=60000"
})
class QuotationOutboxPublisherRabbitMqTests {

    @Autowired private QuotationOutboxRepository outboxRepository;
    @Autowired private QuotationOutboxPublisher outboxPublisher;
    @Autowired private RabbitTemplate rabbitTemplate;
    @Autowired private RabbitAdmin rabbitAdmin;
    @Autowired private TopicExchange fixforwardEventsExchange;
    @MockitoBean private QuotationAiClient aiClient;
    @MockitoBean private QuotationInternalServiceClient internalClient;

    @Test
    void publishesPersistentQuotationAcceptedEventAfterBrokerConfirmation() {
        UUID eventId = UUID.randomUUID();
        UUID quotationId = UUID.randomUUID();
        String queueName = "quotation-outbox-it-" + UUID.randomUUID();
        String payload = """
                {"eventId":"%s","eventType":"QuotationAccepted","schemaVersion":1,
                 "occurredAt":"%s","quotationId":"%s","repairRequestId":"%s"}
                """.formatted(eventId, Instant.now(), quotationId, UUID.randomUUID());

        rabbitAdmin.declareQueue(new Queue(queueName, true, false, true));
        rabbitAdmin.declareBinding(new Binding(queueName, Binding.DestinationType.QUEUE,
                fixforwardEventsExchange.getName(), "quotation.accepted.v1", null));
        outboxRepository.saveAndFlush(QuotationOutboxEvent.create(
                eventId, "QuotationAccepted", 1, "Quotation", quotationId,
                "quotation.accepted.v1", payload, Instant.now()));

        outboxPublisher.publishPending();

        Message delivered = rabbitTemplate.receive(queueName, 5_000);
        assertThat(delivered).isNotNull();
        assertThat(new String(delivered.getBody(), StandardCharsets.UTF_8)).isEqualTo(payload);
        assertThat(delivered.getMessageProperties().getMessageId()).isEqualTo(eventId.toString());
        assertThat(delivered.getMessageProperties().getContentType()).isEqualTo("application/json");
        assertThat(delivered.getMessageProperties().getReceivedDeliveryMode())
                .isEqualTo(org.springframework.amqp.core.MessageDeliveryMode.PERSISTENT);

        QuotationOutboxEvent published = outboxRepository.findById(eventId).orElseThrow();
        assertThat(published.getPublishedAt()).isNotNull();
        assertThat(published.getPublishAttempts()).isZero();
        rabbitAdmin.deleteQueue(queueName);
    }
}
