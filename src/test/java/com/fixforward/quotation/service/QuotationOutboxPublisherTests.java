package com.fixforward.quotation.service;

import com.fixforward.quotation.domain.QuotationOutboxEvent;
import com.fixforward.quotation.repo.QuotationOutboxRepository;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.core.MessagePostProcessor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class QuotationOutboxPublisherTests {

    @Test
    void marksEventPublishedOnlyAfterPositiveBrokerConfirmation() throws Exception {
        QuotationOutboxRepository repository = mock(QuotationOutboxRepository.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        UUID eventId = UUID.randomUUID();
        QuotationOutboxEvent event = QuotationOutboxEvent.create(
                eventId, "QuotationAccepted", 1, "Quotation", UUID.randomUUID(),
                "quotation.accepted.v1", "{\"eventType\":\"QuotationAccepted\"}", Instant.now());
        when(repository.findTop100ByPublishedAtIsNullOrderByOccurredAtAsc()).thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(4);
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(eq("fixforward.events"), eq("quotation.accepted.v1"),
                anyString(), any(MessagePostProcessor.class), any(CorrelationData.class));

        new QuotationOutboxPublisher(repository, rabbitTemplate, "quotation.accepted.v1").publishPending();

        assertNotNull(event.getPublishedAt());
        assertEquals(0, event.getPublishAttempts());
        verify(rabbitTemplate).convertAndSend(eq("fixforward.events"), eq("quotation.accepted.v1"),
                anyString(), any(MessagePostProcessor.class), any(CorrelationData.class));
    }

    @Test
    void leavesEventPendingAndRecordsFailureWhenBrokerRejectsPublish() throws Exception {
        QuotationOutboxRepository repository = mock(QuotationOutboxRepository.class);
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        QuotationOutboxEvent event = QuotationOutboxEvent.create(
                UUID.randomUUID(), "QuotationAccepted", 1, "Quotation", UUID.randomUUID(),
                "quotation.accepted.v1", "{\"eventType\":\"QuotationAccepted\"}", Instant.now());
        when(repository.findTop100ByPublishedAtIsNullOrderByOccurredAtAsc()).thenReturn(List.of(event));
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(4);
            correlation.getFuture().complete(new CorrelationData.Confirm(false, "broker nack"));
            return null;
        }).when(rabbitTemplate).convertAndSend(eq("fixforward.events"), eq("quotation.accepted.v1"),
                anyString(), any(MessagePostProcessor.class), any(CorrelationData.class));

        new QuotationOutboxPublisher(repository, rabbitTemplate, "quotation.accepted.v1").publishPending();

        assertNull(event.getPublishedAt());
        assertEquals(1, event.getPublishAttempts());
        assertEquals("RabbitMQ did not confirm event: broker nack", event.getLastError());
    }
}
