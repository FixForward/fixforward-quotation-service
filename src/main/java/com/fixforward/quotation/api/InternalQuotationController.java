package com.fixforward.quotation.api;

import com.fixforward.quotation.domain.QuotationStatus;
import com.fixforward.quotation.repo.QuotationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/internal/quotations")
public class InternalQuotationController {
    private final QuotationRepository repository;

    public InternalQuotationController(QuotationRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/{id}/accepted-snapshot")
    public QuotationAcceptedSnapshot acceptedSnapshot(@PathVariable UUID id) {
        var quotation = repository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Quotation not found"));
        if (quotation.getStatus() != QuotationStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Quotation has not been accepted");
        }
        return QuotationAcceptedSnapshot.from(quotation);
    }
}