package com.fixforward.quotation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.quotation.api.*;
import com.fixforward.quotation.domain.*;
import com.fixforward.quotation.repo.QuotationRepository;

class QuotationServiceTests {

    private QuotationRepository repository;
    private QuotationAiClient aiClient;
    private QuotationService service;

    @BeforeEach
    void setUp() {
        repository = mock(QuotationRepository.class);
        aiClient = mock(QuotationAiClient.class);
        service = new QuotationService(repository, aiClient, new ObjectMapper());
        when(repository.save(any(Quotation.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createCalculatesLineTotalsSubtotalTaxAndTotal() {
        var request = createRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        var result = service.create(request);

        assertEquals(2, result.items().size());
        assertEquals(120.00, result.items().get(0).lineTotal().doubleValue(), 0.001);
        assertEquals(45.00, result.items().get(1).lineTotal().doubleValue(), 0.001);
        assertEquals(165.00, result.subtotal().doubleValue(), 0.001);
        assertEquals(33.00, result.tax().doubleValue(), 0.001);
        assertEquals(198.00, result.total().doubleValue(), 0.001);
    }

    @Test
    void getReturnsQuotationAndMissingIdFails() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());
        assertThrows(java.util.NoSuchElementException.class, () -> service.get(id));
    }

    @Test
    void acceptanceRejectsPreviouslyAcceptedQuotationForSameRepair() {
        UUID repairId = UUID.randomUUID();
        Quotation first = quotation(repairId);
        Quotation second = quotation(repairId);
        first.setStatus(QuotationStatus.ACCEPTED);
        when(repository.findById(second.getId())).thenReturn(Optional.of(second));
        when(repository.findByRepairRequestId(repairId)).thenReturn(List.of(first, second));

        var result = service.status(second.getId(), QuotationStatus.ACCEPTED);

        assertEquals(QuotationStatus.ACCEPTED, result.status());
        assertEquals(QuotationStatus.REJECTED, first.getStatus());
    }

    @Test
    void analysisCallsAiWithPersistedQuotationFactsAndStoresStructuredResponse() {
        UUID repairId = UUID.randomUUID();
        Quotation quotation = quotation(repairId);
        when(repository.findById(quotation.getId())).thenReturn(Optional.of(quotation));
        when(aiClient.analyze(any())).thenReturn(new QuotationAnalysisResponse(
                "Summary", "Price breakdown", "Value detail", List.of("Risk"),
                List.of("Ask provider"), "Clarify first", "Advisory only"));

        var result = service.analysis(quotation.getId());

        assertTrue(result.aiAnalysis().contains("Summary"));
        assertTrue(result.aiAnalysis().contains("Clarify first"));
        verify(aiClient).analyze(argThat(request ->
                request.quotationId().equals(quotation.getId())
                && request.total().compareTo(new BigDecimal("198.00")) == 0
                && request.items().size() == 2));
    }

    @Test
    void aiFailureDoesNotSilentlyProduceFallbackAnalysis() {
        Quotation quotation = quotation(UUID.randomUUID());
        when(repository.findById(quotation.getId())).thenReturn(Optional.of(quotation));
        when(aiClient.analyze(any())).thenThrow(new QuotationAiServiceException("AI unavailable"));
        assertThrows(QuotationAiServiceException.class, () -> service.analysis(quotation.getId()));
    }

    @Test
    void comparisonReturnsAllQuotationsForRepairRequest() {
        UUID repairId = UUID.randomUUID();
        Quotation first = quotation(repairId);
        Quotation second = quotation(repairId);
        when(repository.findByRepairRequestId(repairId)).thenReturn(List.of(first, second));
        assertEquals(2, service.forRequest(repairId).size());
    }

    private QuotationRequests.Create createRequest(UUID repairId, UUID providerId, UUID customerId) {
        return new QuotationRequests.Create(repairId, providerId, customerId, "EUR", List.of(
                new QuotationRequests.Item("PART", "Replacement pump", BigDecimal.ONE, new BigDecimal("120.00")),
                new QuotationRequests.Item("LABOUR", "Installation", BigDecimal.ONE, new BigDecimal("45.00"))));
    }

    private Quotation quotation(UUID repairId) {
        Quotation q = new Quotation(repairId, UUID.randomUUID(), UUID.randomUUID(), "EUR");
        q.addItem(new QuotationItem("PART", "Replacement pump", BigDecimal.ONE, new BigDecimal("120.00")));
        q.addItem(new QuotationItem("LABOUR", "Installation", BigDecimal.ONE, new BigDecimal("45.00")));
        q.setSubtotal(new BigDecimal("165.00"));
        q.setTax(new BigDecimal("33.00"));
        q.setTotal(new BigDecimal("198.00"));
        return q;
    }
}
