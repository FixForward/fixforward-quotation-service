package com.fixforward.quotation.api;

import java.time.Instant;
import java.util.UUID;

public record QuotationAcceptedEvent(
        UUID eventId,
        String eventType,
        int schemaVersion,
        Instant occurredAt,
        UUID quotationId,
        UUID repairRequestId) { }
