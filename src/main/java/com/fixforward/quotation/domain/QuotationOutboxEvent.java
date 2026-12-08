package com.fixforward.quotation.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "quotation_outbox_events", indexes = @Index(name = "quotation_outbox_pending_idx", columnList = "published_at, occurred_at"))
public class QuotationOutboxEvent {
    @Id
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;
    @Column(name = "event_type", nullable = false, length = 120)
    private String eventType;
    @Column(name = "schema_version", nullable = false)
    private int schemaVersion;
    @Column(name = "aggregate_type", nullable = false, length = 80)
    private String aggregateType;
    @Column(name = "aggregate_id", nullable = false)
    private UUID aggregateId;
    @Column(name = "routing_key", nullable = false, length = 180)
    private String routingKey;
    @Column(nullable = false, columnDefinition = "text")
    private String payload;
    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;
    @Column(name = "published_at")
    private Instant publishedAt;
    @Column(name = "publish_attempts", nullable = false)
    private int publishAttempts;
    @Column(name = "last_error", length = 1000)
    private String lastError;

    protected QuotationOutboxEvent() {}

    public static QuotationOutboxEvent create(UUID eventId, String eventType, int schemaVersion,
            String aggregateType, UUID aggregateId, String routingKey, String payload, Instant occurredAt) {
        QuotationOutboxEvent event = new QuotationOutboxEvent();
        event.eventId = eventId;
        event.eventType = eventType;
        event.schemaVersion = schemaVersion;
        event.aggregateType = aggregateType;
        event.aggregateId = aggregateId;
        event.routingKey = routingKey;
        event.payload = payload;
        event.occurredAt = occurredAt;
        return event;
    }

    public void markPublished() { this.publishedAt = Instant.now(); this.lastError = null; }
    public void recordFailure(String error) {
        this.publishAttempts++;
        this.lastError = error == null ? "Unknown publishing failure" : error.substring(0, Math.min(error.length(), 1000));
    }
    public UUID getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public int getSchemaVersion() { return schemaVersion; }
    public UUID getAggregateId() { return aggregateId; }
    public String getRoutingKey() { return routingKey; }
    public String getPayload() { return payload; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getPublishedAt() { return publishedAt; }
    public int getPublishAttempts() { return publishAttempts; }
    public String getLastError() { return lastError; }
}