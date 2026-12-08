package com.fixforward.quotation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.fixforward.quotation.api.QuotationAnalysisResponse;
import com.fixforward.quotation.service.QuotationAiClient;
import com.fixforward.quotation.service.QuotationAiServiceException;

@SpringBootTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@AutoConfigureMockMvc
class QuotationApiIntegrationTests {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;
    @MockitoBean QuotationAiClient aiClient;

    @Test
    void completeQuotationLifecyclePersistsAndComparesQuotes() throws Exception {
        String repairId = "11111111-1111-4111-8111-111111111111";
        String firstId = createQuotation(repairId, "22222222-2222-4222-8222-222222222222");
        String secondId = createQuotation(repairId, "33333333-3333-4333-8333-333333333333");

        mvc.perform(get("/api/v1/quotations/" + firstId).with(authenticated()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal").value(165.0))
                .andExpect(jsonPath("$.tax").value(33.0))
                .andExpect(jsonPath("$.total").value(198.0))
                .andExpect(jsonPath("$.items.length()").value(2));

        mvc.perform(get("/api/v1/quotations").param("repairRequestId", repairId).with(authenticated()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mvc.perform(post("/api/v1/quotations/" + firstId + "/accept").with(authenticated()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mvc.perform(post("/api/v1/quotations/" + secondId + "/accept").with(authenticated()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mvc.perform(get("/api/v1/quotations/" + firstId).with(authenticated()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void rejectsInvalidCreateRequestAndReturnsNotFoundForUnknownQuotation() throws Exception {
        mvc.perform(post("/api/v1/quotations").with(authenticated())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currency\":\"EURO\",\"items\":[]}"))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/v1/quotations/aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa").with(authenticated()))
                .andExpect(status().isNotFound());
    }

    @Test
    void analysisEndpointPersistsAiResponseAndReturnsGatewayErrorOnProviderFailure() throws Exception {
        String quotationId = createQuotation("44444444-4444-4444-8444-444444444444",
                "55555555-5555-4555-8555-555555555555");
        when(aiClient.analyze(any())).thenReturn(new QuotationAnalysisResponse(
                "Summary", "Price assessment", "Value assessment", List.of(),
                List.of("Confirm warranty"), "Ask provider", "Advisory only"));

        mvc.perform(post("/api/v1/quotations/" + quotationId + "/analysis").with(authenticated()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiAnalysis").value(org.hamcrest.Matchers.containsString("Summary")));

        when(aiClient.analyze(any())).thenThrow(new QuotationAiServiceException("upstream unavailable"));
        mvc.perform(post("/api/v1/quotations/" + quotationId + "/analysis").with(authenticated()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error").value("AI quotation analysis is currently unavailable."));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor authenticated() {
        return SecurityMockMvcRequestPostProcessors.jwt().authorities(
                new SimpleGrantedAuthority("ROLE_PROVIDER"),
                new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    private String createQuotation(String repairId, String providerId) throws Exception {
        String body = """
                {
                  "repairRequestId":"%s",
                  "providerId":"%s",
                  "customerId":"66666666-6666-4666-8666-666666666666",
                  "currency":"EUR",
                  "items":[
                    {"kind":"PART","description":"Replacement pump","quantity":1,"unitPrice":120},
                    {"kind":"LABOUR","description":"Installation","quantity":1,"unitPrice":45}
                  ]
                }
                """.formatted(repairId, providerId);
        String response = mvc.perform(post("/api/v1/quotations").with(authenticated())
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(198.0))
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(response);
        return json.get("id").asText();
    }
}
