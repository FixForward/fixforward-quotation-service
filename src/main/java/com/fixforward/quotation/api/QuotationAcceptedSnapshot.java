package com.fixforward.quotation.api;

import com.fixforward.quotation.domain.Quotation;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record QuotationAcceptedSnapshot(
        UUID quotationId,
        UUID repairRequestId,
        UUID customerId,
        UUID providerId,
        String currency,
        BigDecimal subtotal,
        BigDecimal tax,
        BigDecimal total,
        String status,
        Instant acceptedAt) {
    public static QuotationAcceptedSnapshot from(Quotation quotation) {
        return new QuotationAcceptedSnapshot(
                quotation.getId(), quotation.getRepairRequestId(), quotation.getCustomerId(),
                quotation.getProviderId(), quotation.getCurrency(), quotation.getSubtotal(),
                quotation.getTax(), quotation.getTotal(), quotation.getStatus().name(),
                quotation.getUpdatedAt());
    }
}