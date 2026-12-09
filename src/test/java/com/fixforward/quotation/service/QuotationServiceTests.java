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
import org.springframework.web.server.ResponseStatusException;

import com.fixforward.quotation.api.*;
import com.fixforward.quotation.domain.*;
import com.fixforward.quotation.repo.QuotationRepository;
import com.fixforward.quotation.repo.QuotationOutboxRepository;
import tools.jackson.databind.ObjectMapper;

class QuotationServiceTests {
    private QuotationRepository repository;
    private QuotationAiClient aiClient;
    private QuotationInternalServiceClient internalClient;
    private QuotationOutboxRepository outboxRepository;
    private ObjectMapper objectMapper;
    private QuotationService service;
    private final UUID customerId = UUID.randomUUID();
    private final UUID providerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        repository = mock(QuotationRepository.class);
        aiClient = mock(QuotationAiClient.class);
        internalClient = mock(QuotationInternalServiceClient.class);
        outboxRepository = mock(QuotationOutboxRepository.class);
        objectMapper = new ObjectMapper();
        service = new QuotationService(repository, aiClient, internalClient, outboxRepository, objectMapper);
        when(repository.save(any(Quotation.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(internalClient.getReadyRepairRequest(any())).thenAnswer(invocation ->
                new QuotationInternalServiceClient.RepairRequestContext(
                        invocation.getArgument(0), customerId, "READY_FOR_MATCHING"));
        doNothing().when(internalClient).requireMatchedProvider(any(), any());
    }

    @Test
    void createCalculatesTotalsAndUsesOnlyAuthoritativeOwnerAndJwtProvider() {
        UUID repairId = UUID.randomUUID();
        var result = service.create(createRequest(repairId), providerId);
        assertEquals(2, result.items().size());
        assertEquals(165.00, result.subtotal().doubleValue(), 0.001);
        assertEquals(33.00, result.tax().doubleValue(), 0.001);
        assertEquals(198.00, result.total().doubleValue(), 0.001);
        assertEquals(customerId, result.customerId());
        assertEquals(providerId, result.providerId());
        verify(internalClient).requireMatchedProvider(repairId, providerId);
    }

    @Test
    void refusesCreateWhenRepairRequestIsNotReadyOrHasNoAuthoritativeOwner() {
        UUID repairId = UUID.randomUUID();
        when(internalClient.getReadyRepairRequest(repairId))
                .thenReturn(new QuotationInternalServiceClient.RepairRequestContext(repairId, customerId, "PENDING"));
        assertThrows(ResponseStatusException.class, () -> service.create(createRequest(repairId), providerId));
        verify(internalClient, never()).requireMatchedProvider(any(), any());
    }

    @Test
    void refusesCreateWhenProviderIsNotInMatchingCandidates() {
        UUID repairId = UUID.randomUUID();
        doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN))
                .when(internalClient).requireMatchedProvider(repairId, providerId);
        assertThrows(ResponseStatusException.class, () -> service.create(createRequest(repairId), providerId));
        verify(repository, never()).save(any());
    }

    @Test
    void customerAndProviderReadsAreIndividuallyOwnerScoped() {
        Quotation quotation = quotation(UUID.randomUUID());
        when(repository.findById(quotation.getId())).thenReturn(Optional.of(quotation));
        assertThrows(ResponseStatusException.class,
                () -> service.get(quotation.getId(), UUID.randomUUID(), true));
        assertThrows(ResponseStatusException.class,
                () -> service.get(quotation.getId(), UUID.randomUUID(), false));
        assertEquals(quotation.getId(), service.get(quotation.getId(), quotation.getCustomerId(), true).id());
        assertEquals(quotation.getId(), service.get(quotation.getId(), quotation.getProviderId(), false).id());
    }

    @Test
    void acceptanceRejectsAnotherQuoteAfterOneHasAlreadyBeenAccepted() {
        UUID repairId = UUID.randomUUID();
        Quotation first = quotation(repairId);
        Quotation second = quotation(repairId);
        first.setStatus(QuotationStatus.ACCEPTED);
        when(repository.findRepairRequestIdById(second.getId())).thenReturn(Optional.of(repairId));
        when(repository.findByRepairRequestIdForUpdate(repairId)).thenReturn(List.of(first, second));
        assertThrows(ResponseStatusException.class,
                () -> service.accept(second.getId(), second.getCustomerId()));
        assertEquals(QuotationStatus.ACCEPTED, first.getStatus());
        verify(outboxRepository, never()).save(any());
    }

    @Test
    void acceptancePersistsOutboxEventAlongsideAcceptedQuotation() {
        UUID repairId = UUID.randomUUID();
        Quotation quotation = quotation(repairId);
        when(repository.findRepairRequestIdById(quotation.getId())).thenReturn(Optional.of(repairId));
        when(repository.findByRepairRequestIdForUpdate(repairId)).thenReturn(List.of(quotation));
        when(repository.save(any(Quotation.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(outboxRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.accept(quotation.getId(), customerId);

        assertEquals(QuotationStatus.ACCEPTED, result.status());
        verify(outboxRepository).save(argThat(event ->
                event.getEventType().equals("QuotationAccepted")
                        && event.getAggregateId().equals(quotation.getId())
                        && event.getRoutingKey().equals("quotation.accepted.v1")));
    }

    @Test
    void providerCanOnlyCancelTheirOwnQuotation() {
        Quotation quotation = quotation(UUID.randomUUID());
        when(repository.findById(quotation.getId())).thenReturn(Optional.of(quotation));
        assertThrows(ResponseStatusException.class,
                () -> service.providerStatus(quotation.getId(), QuotationStatus.ACCEPTED, quotation.getProviderId()));
        assertThrows(ResponseStatusException.class,
                () -> service.providerStatus(quotation.getId(), QuotationStatus.CANCELLED, UUID.randomUUID()));
        assertEquals(QuotationStatus.CANCELLED,
                service.providerStatus(quotation.getId(), QuotationStatus.CANCELLED, quotation.getProviderId()).status());
    }

    @Test
    void analysisCallsAiOnlyForOwningCustomer() {
        Quotation quotation = quotation(UUID.randomUUID());
        when(repository.findById(quotation.getId())).thenReturn(Optional.of(quotation));
        when(aiClient.analyze(any())).thenReturn(new QuotationAnalysisResponse(
                "Summary", "Price breakdown", "Value detail", List.of("Risk"),
                List.of("Ask provider"), "Clarify first", "Advisory only"));
        assertThrows(ResponseStatusException.class,
                () -> service.analysis(quotation.getId(), UUID.randomUUID()));
        var result = service.analysis(quotation.getId(), quotation.getCustomerId());
        assertTrue(result.aiAnalysis().contains("Summary"));
        verify(aiClient, times(1)).analyze(any());
    }

    @Test
    void comparisonRequiresAuthoritativeRepairRequestOwnership() {
        UUID repairId = UUID.randomUUID();
        when(repository.findByRepairRequestId(repairId)).thenReturn(List.of(quotation(repairId), quotation(repairId)));
        assertThrows(ResponseStatusException.class, () -> service.forRequest(repairId, UUID.randomUUID()));
        assertEquals(2, service.forRequest(repairId, customerId).size());
    }

    private QuotationRequests.Create createRequest(UUID repairId) {
        return new QuotationRequests.Create(repairId, "EUR", List.of(
                new QuotationRequests.Item("PART", "Replacement pump", BigDecimal.ONE, new BigDecimal("120.00")),
                new QuotationRequests.Item("LABOUR", "Installation", BigDecimal.ONE, new BigDecimal("45.00"))));
    }

    private Quotation quotation(UUID repairId) {
        Quotation q = new Quotation(repairId, providerId, customerId, "EUR");
        q.addItem(new QuotationItem("PART", "Replacement pump", BigDecimal.ONE, new BigDecimal("120.00")));
        q.addItem(new QuotationItem("LABOUR", "Installation", BigDecimal.ONE, new BigDecimal("45.00")));
        q.setSubtotal(new BigDecimal("165.00"));
        q.setTax(new BigDecimal("33.00"));
        q.setTotal(new BigDecimal("198.00"));
        return q;
    }
}
