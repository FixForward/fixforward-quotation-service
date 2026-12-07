package com.fixforward.quotation.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.quotation.api.*;
import com.fixforward.quotation.domain.*;
import com.fixforward.quotation.repo.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.*;
import java.util.*;

@Service
public class QuotationService {
    private final QuotationRepository repo;
    private final QuotationAiClient aiClient;
    private final ObjectMapper objectMapper;

    public QuotationService(QuotationRepository repo, QuotationAiClient aiClient, ObjectMapper objectMapper) {
        this.repo = repo;
        this.aiClient = aiClient;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public QuotationResponses.Detail create(QuotationRequests.Create request) {
        Quotation quotation = new Quotation(request.repairRequestId(), request.providerId(),
                request.customerId(), request.currency() == null ? "EUR" : request.currency());
        for (var item : request.items()) {
            quotation.addItem(new QuotationItem(item.kind(), item.description(), item.quantity(), item.unitPrice()));
        }
        calculate(quotation);
        return QuotationResponses.Detail.of(repo.save(quotation));
    }

    private void calculate(Quotation quotation) {
        BigDecimal subtotal = quotation.getItems().stream()
                .map(QuotationItem::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        quotation.setSubtotal(subtotal);
        quotation.setTax(subtotal.multiply(new BigDecimal("0.20")).setScale(2, RoundingMode.HALF_UP));
        quotation.setTotal(quotation.getSubtotal().add(quotation.getTax()).setScale(2, RoundingMode.HALF_UP));
    }

    @Transactional(readOnly = true)
    public QuotationResponses.Detail get(UUID id) {
        return repo.findById(id).map(QuotationResponses.Detail::of)
                .orElseThrow(() -> new NoSuchElementException("Quotation not found"));
    }

    @Transactional(readOnly = true)
    public List<QuotationResponses.Detail> forRequest(UUID id) {
        return repo.findByRepairRequestId(id).stream().map(QuotationResponses.Detail::of).toList();
    }

    @Transactional
    public QuotationResponses.Detail status(UUID id, QuotationStatus status) {
        Quotation quotation = repo.findById(id).orElseThrow(() -> new NoSuchElementException("Quotation not found"));
        if (status == QuotationStatus.ACCEPTED) {
            repo.findByRepairRequestId(quotation.getRepairRequestId()).stream()
                    .filter(other -> !other.getId().equals(id) && other.getStatus() == QuotationStatus.ACCEPTED)
                    .forEach(other -> other.setStatus(QuotationStatus.REJECTED));
        }
        quotation.setStatus(status);
        return QuotationResponses.Detail.of(repo.save(quotation));
    }

    @Transactional
    public QuotationResponses.Detail analysis(UUID id) {
        Quotation quotation = repo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Quotation not found"));
        QuotationAnalysisRequest request = new QuotationAnalysisRequest(
                quotation.getId(),
                quotation.getRepairRequestId(),
                quotation.getCurrency(),
                quotation.getSubtotal(),
                quotation.getTax(),
                quotation.getTotal(),
                quotation.getItems().stream()
                        .map(item -> new QuotationAnalysisRequest.Item(
                                item.getKind(), item.getDescription(), item.getQuantity(),
                                item.getUnitPrice(), item.getLineTotal()))
                        .toList());
        QuotationAnalysisResponse analysis = aiClient.analyze(request);
        try {
            quotation.setAiAnalysis(objectMapper.writeValueAsString(analysis));
        } catch (JsonProcessingException exception) {
            throw new QuotationAiServiceException("AI analysis response could not be stored.", exception);
        }
        return QuotationResponses.Detail.of(repo.save(quotation));
    }
}
