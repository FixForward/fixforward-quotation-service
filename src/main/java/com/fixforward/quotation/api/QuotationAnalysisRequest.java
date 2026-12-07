package com.fixforward.quotation.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Internal AI Service contract. Contains only the persisted quotation facts required for analysis. */
public record QuotationAnalysisRequest(
        UUID quotationId,
        UUID repairRequestId,
        String currency,
        BigDecimal subtotal,
        BigDecimal tax,
        BigDecimal total,
        List<Item> items) {
    public record Item(String kind, String description, BigDecimal quantity,
                       BigDecimal unitPrice, BigDecimal lineTotal) {}
}
