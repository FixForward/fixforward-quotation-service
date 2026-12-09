package com.fixforward.quotation.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class QuotationRequests {
    private QuotationRequests() {}
    public record Item(
            @NotBlank String kind,
            @NotBlank String description,
            @Positive BigDecimal quantity,
            @PositiveOrZero BigDecimal unitPrice) {}
    /** Customer and provider identities are intentionally absent; both come from trusted services/JWTs. */
    public record Create(
            @NotNull UUID repairRequestId,
            @Pattern(regexp = "[A-Z]{3}") String currency,
            @NotEmpty List<@Valid Item> items) {}
    public record Status(@NotNull com.fixforward.quotation.domain.QuotationStatus status) {}
}
