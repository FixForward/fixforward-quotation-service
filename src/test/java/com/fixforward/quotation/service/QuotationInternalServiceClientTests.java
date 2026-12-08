package com.fixforward.quotation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class QuotationInternalServiceClientTests {

    @Test
    void resolvesProviderAndChecksRepairOwnershipAndMatchingWithDedicatedMachineToken() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        QuotationInternalServiceClient client = new QuotationInternalServiceClient(
                builder,
                "http://identity.test/oauth2/token",
                "quotation-service",
                "quotation-secret",
                "http://repair.test",
                "http://matching.test",
                "http://provider.test");

        UUID providerId = UUID.randomUUID();
        UUID repairRequestId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        server.expect(requestTo("http://provider.test/api/providers/me"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer provider-user-token"))
                .andRespond(withSuccess("{\"providerId\":\"" + providerId + "\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo("http://identity.test/oauth2/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", org.hamcrest.Matchers.startsWith("Basic ")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("grant_type=client_credentials")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("scope=matching.read")))
                .andRespond(withSuccess("{\"access_token\":\"machine-token\",\"expires_in\":300,\"token_type\":\"Bearer\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo("http://repair.test/internal/v1/repair-requests/" + repairRequestId + "/matching-snapshot"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer machine-token"))
                .andRespond(withSuccess("{\"repairRequestId\":\"" + repairRequestId
                        + "\",\"customerId\":\"" + customerId
                        + "\",\"status\":\"READY_FOR_MATCHING\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo("http://matching.test/internal/v1/matching/repair-requests/"
                        + repairRequestId + "/providers/" + providerId))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer machine-token"))
                .andRespond(withSuccess("{\"repairRequestId\":\"" + repairRequestId
                        + "\",\"providerId\":\"" + providerId
                        + "\",\"eligible\":true}", MediaType.APPLICATION_JSON));

        assertEquals(providerId, client.resolveProviderId("provider-user-token"));
        var context = client.getReadyRepairRequest(repairRequestId);
        assertEquals(customerId, context.customerId());
        assertEquals("READY_FOR_MATCHING", context.status());
        client.requireMatchedProvider(repairRequestId, providerId);
        server.verify();
    }
}
