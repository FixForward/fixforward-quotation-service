package com.fixforward.quotation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.fixforward.quotation.api.QuotationAnalysisRequest;

class QuotationAiClientTests {

    @Test
    void sendsQuotationFactsToInternalAiEndpointWithServiceToken() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        QuotationAiClient client = new QuotationAiClient(builder, "http://ai.test", "dev-token");
        var item = new QuotationAnalysisRequest.Item("PART", "Pump", BigDecimal.ONE,
                new BigDecimal("10.00"), new BigDecimal("10.00"));
        var request = new QuotationAnalysisRequest(UUID.randomUUID(), UUID.randomUUID(),
                "EUR", new BigDecimal("10.00"), new BigDecimal("2.00"),
                new BigDecimal("12.00"), List.of(item));

        server.expect(requestTo("http://ai.test/api/v1/quotation-analyses"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header("X-Service-Token", "dev-token"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andRespond(withSuccess("""
                        {"summary":"Summary","priceAssessment":"Price","valueAssessment":"Value",
                         "risks":[],"questionsForProvider":[],"recommendation":"Ask provider",
                         "disclaimer":"Advisory only"}
                        """, MediaType.APPLICATION_JSON));

        var response = client.analyze(request);
        assertEquals("Summary", response.summary());
        server.verify();
    }

    @Test
    void rejectsAnEmptySuccessfulAiResponseAsBadGatewayFailure() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        QuotationAiClient client = new QuotationAiClient(builder, "http://ai.test", "dev-token");
        var request = new QuotationAnalysisRequest(UUID.randomUUID(), UUID.randomUUID(),
                "EUR", BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, List.of());

        server.expect(requestTo("http://ai.test/api/v1/quotation-analyses"))
                .andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        assertThrows(QuotationAiServiceException.class, () -> client.analyze(request));
        server.verify();
    }

    @Test
    void rejectsIncompleteStructuredAiResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        QuotationAiClient client = new QuotationAiClient(builder, "http://ai.test", "dev-token");
        var request = new QuotationAnalysisRequest(UUID.randomUUID(), UUID.randomUUID(),
                "EUR", BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, List.of());

        server.expect(requestTo("http://ai.test/api/v1/quotation-analyses"))
                .andRespond(withSuccess("""
                        {"summary":"Summary","priceAssessment":"Price","valueAssessment":"Value",
                         "risks":[],"questionsForProvider":[],"recommendation":"Ask provider"}
                        """, MediaType.APPLICATION_JSON));

        assertThrows(QuotationAiServiceException.class, () -> client.analyze(request));
        server.verify();
    }

    @Test
    void refusesToCallAiWhenServiceTokenIsMissing() {
        var client = new QuotationAiClient(RestClient.builder(), "http://ai.test", "");
        var request = new QuotationAnalysisRequest(UUID.randomUUID(), UUID.randomUUID(),
                "EUR", BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, List.of());
        assertThrows(QuotationAiServiceException.class, () -> client.analyze(request));
    }
}
