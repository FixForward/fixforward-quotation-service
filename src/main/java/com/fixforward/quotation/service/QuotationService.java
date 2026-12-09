package com.fixforward.quotation.service;

import com.fixforward.quotation.api.*;
import com.fixforward.quotation.domain.*;
import com.fixforward.quotation.repo.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.*;
import java.util.*;
import java.time.Instant;
import tools.jackson.databind.ObjectMapper;

@Service
public class QuotationService {
    private final QuotationRepository repo;
    private final QuotationAiClient aiClient;
    private final QuotationInternalServiceClient internalClient;
    private final QuotationOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public QuotationService(
            QuotationRepository repo,
            QuotationAiClient aiClient,
            QuotationInternalServiceClient internalClient,
            QuotationOutboxRepository outboxRepository,
            ObjectMapper objectMapper) {
        this.repo = repo;
        this.aiClient = aiClient;
        this.internalClient = internalClient;
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    public QuotationResponses.Detail create(QuotationRequests.Create request, UUID authenticatedProviderId) {
        if (authenticatedProviderId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Provider identity is missing");
        }
        var repairRequest = internalClient.getReadyRepairRequest(request.repairRequestId());
        if (repairRequest == null || !request.repairRequestId().equals(repairRequest.repairRequestId())
                || repairRequest.customerId() == null
                || !"READY_FOR_MATCHING".equals(repairRequest.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Repair request is not ready or its authoritative owner could not be verified");
        }
        internalClient.requireMatchedProvider(request.repairRequestId(), authenticatedProviderId);

        Quotation quotation = new Quotation(request.repairRequestId(), authenticatedProviderId,
                repairRequest.customerId(), request.currency() == null ? "EUR" : request.currency());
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
    public QuotationResponses.Detail get(UUID id, UUID userId, boolean customer) {
        Quotation quotation = find(id);
        assertOwner(quotation, userId, customer);
        return QuotationResponses.Detail.of(quotation);
    }

    public List<QuotationResponses.Detail> forRequest(UUID id, UUID authenticatedCustomerId) {
        var context = internalClient.getReadyRepairRequest(id);
        if (context == null || !id.equals(context.repairRequestId())
                || !authenticatedCustomerId.equals(context.customerId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Repair request not found");
        }
        return repo.findByRepairRequestId(id).stream().map(QuotationResponses.Detail::of).toList();
    }

    @Transactional
    public QuotationResponses.Detail providerStatus(UUID id, QuotationStatus status, UUID providerId) {
        Quotation quotation = find(id);
        assertOwner(quotation, providerId, false);
        if (status != QuotationStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Providers may only cancel their own quotation; acceptance is customer-controlled");
        }
        if (quotation.getStatus() != QuotationStatus.SUBMITTED
                && quotation.getStatus() != QuotationStatus.DRAFT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Quotation cannot be cancelled from its current status");
        }
        quotation.setStatus(status);
        return QuotationResponses.Detail.of(repo.save(quotation));
    }

    @Transactional
    public QuotationResponses.Detail accept(UUID id, UUID customerId) {
        // Read only the parent ID first so no quotation entity is cached before row locks are acquired.
        UUID repairRequestId = repo.findRepairRequestIdById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quotation not found"));
        // Lock every quote for this repair request before loading/changing acceptance state.
        // Concurrent accept calls for different quotes now serialize on the same rows.
        List<Quotation> requestQuotes = repo.findByRepairRequestIdForUpdate(repairRequestId);
        Quotation quotation = requestQuotes.stream()
                .filter(candidate -> candidate.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quotation not found"));
        assertOwner(quotation, customerId, true);
        if (quotation.getStatus() != QuotationStatus.SUBMITTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only a submitted quotation can be accepted");
        }
        boolean anotherQuotationAlreadyAccepted = requestQuotes.stream()
                .anyMatch(other -> !other.getId().equals(id) && other.getStatus() == QuotationStatus.ACCEPTED);
        if (anotherQuotationAlreadyAccepted) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Another quotation has already been accepted for this repair request");
        }
        requestQuotes.stream()
                .filter(other -> !other.getId().equals(id) && other.getStatus() == QuotationStatus.SUBMITTED)
                .forEach(other -> other.setStatus(QuotationStatus.REJECTED));
        quotation.setStatus(QuotationStatus.ACCEPTED);
        repo.saveAll(requestQuotes);
        Quotation saved = quotation;

        // The accepted state and its integration event must commit or roll back together.
        UUID eventId = UUID.randomUUID();
        Instant occurredAt = Instant.now();
        QuotationAcceptedEvent event = new QuotationAcceptedEvent(
                eventId, "QuotationAccepted", 1, occurredAt, saved.getId(), saved.getRepairRequestId());
        try {
            String payload = objectMapper.writeValueAsString(event);
            outboxRepository.save(QuotationOutboxEvent.create(
                    eventId, "QuotationAccepted", 1, "Quotation", saved.getId(),
                    "quotation.accepted.v1", payload, occurredAt));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not persist QuotationAccepted outbox event", exception);
        }
        return QuotationResponses.Detail.of(saved);
    }

    public QuotationResponses.Detail analysis(UUID id, UUID customerId) {
        Quotation quotation = find(id);
        assertOwner(quotation, customerId, true);
        QuotationAnalysisRequest request = new QuotationAnalysisRequest(
                quotation.getId(), quotation.getRepairRequestId(), quotation.getCurrency(),
                quotation.getSubtotal(), quotation.getTax(), quotation.getTotal(),
                quotation.getItems().stream()
                        .map(item -> new QuotationAnalysisRequest.Item(
                                item.getKind(), item.getDescription(), item.getQuantity(),
                                item.getUnitPrice(), item.getLineTotal()))
                        .toList());
        QuotationAnalysisResponse analysis = aiClient.analyze(request);
        quotation.setAiAnalysis(toJson(analysis));
        return QuotationResponses.Detail.of(repo.save(quotation));
    }

    private Quotation find(UUID id) {
        return repo.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Quotation not found"));
    }

    private void assertOwner(Quotation quotation, UUID userId, boolean customer) {
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated identity is missing");
        boolean owns = customer
                ? userId.equals(quotation.getCustomerId())
                : userId.equals(quotation.getProviderId());
        if (!owns) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Quotation not found");
    }

    private String toJson(QuotationAnalysisResponse analysis) {
        return "{"
                + "\"summary\":" + jsonString(analysis.summary()) + ","
                + "\"priceAssessment\":" + jsonString(analysis.priceAssessment()) + ","
                + "\"valueAssessment\":" + jsonString(analysis.valueAssessment()) + ","
                + "\"risks\":" + jsonArray(analysis.risks()) + ","
                + "\"questionsForProvider\":" + jsonArray(analysis.questionsForProvider()) + ","
                + "\"recommendation\":" + jsonString(analysis.recommendation()) + ","
                + "\"disclaimer\":" + jsonString(analysis.disclaimer())
                + "}";
    }

    private String jsonArray(List<String> values) {
        if (values == null || values.isEmpty()) return "[]";
        return values.stream().map(this::jsonString)
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    private String jsonString(String value) {
        if (value == null) return "null";
        StringBuilder escaped = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (ch < 0x20) escaped.append(String.format("\\u%04x", (int) ch));
                    else escaped.append(ch);
                }
            }
        }
        return escaped.append('"').toString();
    }
}
