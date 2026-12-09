package com.fixforward.quotation.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fixforward.quotation.api.QuotationAnalysisRequest;
import com.fixforward.quotation.api.QuotationAnalysisResponse;

/** Internal HTTP client for the AI Service quotation-analysis contract. */
@Component
public class QuotationAiClient {

    private final RestClient restClient;
    private final String serviceToken;

    public QuotationAiClient(
            RestClient.Builder builder,
            @Value("${ai.service.base-url:http://localhost:8084}") String baseUrl,
            @Value("${ai.service.shared-token:}") String serviceToken) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.serviceToken = serviceToken == null ? "" : serviceToken;
    }

    public QuotationAnalysisResponse analyze(QuotationAnalysisRequest request) {
        if (serviceToken.isBlank()) {
            throw new QuotationAiServiceException(
                    "AI Service integration is not configured with a development service token.");
        }
        try {
            QuotationAnalysisResponse response = restClient.post()
                    .uri("/api/v1/quotation-analyses")
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .header("X-Service-Token", serviceToken)
                    .body(request)
                    .retrieve()
                    .body(QuotationAnalysisResponse.class);

            if (response == null
                    || isBlank(response.summary())
                    || isBlank(response.priceAssessment())
                    || isBlank(response.valueAssessment())
                    || response.risks() == null
                    || response.questionsForProvider() == null
                    || isBlank(response.recommendation())
                    || isBlank(response.disclaimer())) {
                throw new QuotationAiServiceException(
                        "AI Service returned an incomplete quotation analysis.");
            }
            return response;
        } catch (QuotationAiServiceException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new QuotationAiServiceException(
                    "AI Service quotation analysis is currently unavailable.", exception);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
