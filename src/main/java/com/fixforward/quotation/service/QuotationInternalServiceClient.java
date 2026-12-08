package com.fixforward.quotation.service;

import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Reads authoritative repair-request ownership and matching eligibility.
 * It uses a dedicated Identity client-credentials token, never a customer-supplied owner ID.
 */
@Component
public class QuotationInternalServiceClient {
    private final RestClient http;
    private final String tokenUri;
    private final String clientId;
    private final String clientSecret;
    private final String repairRequestBaseUrl;
    private final String matchingBaseUrl;
    private final String providerBaseUrl;
    private volatile CachedToken cachedToken;

    public QuotationInternalServiceClient(
            RestClient.Builder builder,
            @Value("${identity.token-uri:http://localhost:8080/oauth2/token}") String tokenUri,
            @Value("${quotation.oauth2.client-id:}") String clientId,
            @Value("${quotation.oauth2.client-secret:}") String clientSecret,
            @Value("${quotation.repair-request.base-url:http://localhost:8081}") String repairRequestBaseUrl,
            @Value("${quotation.matching.base-url:http://localhost:8086}") String matchingBaseUrl,
            @Value("${quotation.provider.base-url:http://localhost:8083}") String providerBaseUrl) {
        this.http = builder.build();
        this.tokenUri = tokenUri;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.repairRequestBaseUrl = stripSlash(repairRequestBaseUrl);
        this.matchingBaseUrl = stripSlash(matchingBaseUrl);
        this.providerBaseUrl = stripSlash(providerBaseUrl);
    }

    /** Resolves the Provider Service profile UUID from the original authenticated provider token. */
    public UUID resolveProviderId(String providerAccessToken) {
        if (providerAccessToken == null || providerAccessToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Provider access token is missing");
        }
        try {
            ProviderIdentity profile = http.get()
                    .uri(providerBaseUrl + "/api/providers/me")
                    .headers(headers -> headers.setBearerAuth(providerAccessToken))
                    .retrieve()
                    .body(ProviderIdentity.class);
            if (profile == null || profile.providerId() == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Authenticated identity has no linked provider profile");
            }
            return profile.providerId();
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404 || exception.getStatusCode().value() == 403) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Authenticated identity has no accessible provider profile");
            }
            if (exception.getStatusCode().value() == 401) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Provider identity token was rejected");
            }
            throw upstreamFailure("Provider Service", exception);
        } catch (RuntimeException exception) {
            if (exception instanceof ResponseStatusException status) throw status;
            throw upstreamFailure("Provider Service", exception);
        }
    }

    public RepairRequestContext getReadyRepairRequest(UUID repairRequestId) {
        try {
            return http.get()
                    .uri(repairRequestBaseUrl + "/internal/v1/repair-requests/{id}/matching-snapshot", repairRequestId)
                    .headers(headers -> headers.setBearerAuth(accessToken()))
                    .retrieve()
                    .body(RepairRequestContext.class);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Repair request not found");
            }
            if (exception.getStatusCode().value() == 409) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Repair request is not ready for matching/quotation");
            }
            throw upstreamFailure("Repair Request Service", exception);
        } catch (RuntimeException exception) {
            if (exception instanceof ResponseStatusException status) throw status;
            throw upstreamFailure("Repair Request Service", exception);
        }
    }

    public void requireMatchedProvider(UUID repairRequestId, UUID providerId) {
        try {
            Eligibility response = http.get()
                    .uri(matchingBaseUrl + "/internal/v1/matching/repair-requests/{requestId}/providers/{providerId}",
                            repairRequestId, providerId)
                    .headers(headers -> headers.setBearerAuth(accessToken()))
                    .retrieve()
                    .body(Eligibility.class);
            if (response == null || !response.eligible()
                    || !repairRequestId.equals(response.repairRequestId())
                    || !providerId.equals(response.providerId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Provider is not an eligible match for this repair request");
            }
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404 || exception.getStatusCode().value() == 403) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Provider is not an eligible match for this repair request");
            }
            throw upstreamFailure("Matching Service", exception);
        } catch (RuntimeException exception) {
            if (exception instanceof ResponseStatusException status) throw status;
            throw upstreamFailure("Matching Service", exception);
        }
    }

    private String accessToken() {
        CachedToken current = cachedToken;
        if (current != null && current.expiresAt().isAfter(Instant.now().plusSeconds(20))) {
            return current.value();
        }
        synchronized (this) {
            current = cachedToken;
            if (current != null && current.expiresAt().isAfter(Instant.now().plusSeconds(20))) {
                return current.value();
            }
            if (clientId.isBlank() || clientSecret.isBlank()) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Quotation Service machine credentials are not configured");
            }
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "client_credentials");
            form.add("scope", "matching.read");
            TokenResponse token;
            try {
                token = http.post().uri(tokenUri)
                        .headers(headers -> headers.setBasicAuth(clientId, clientSecret))
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form)
                        .retrieve().body(TokenResponse.class);
            } catch (RuntimeException exception) {
                throw upstreamFailure("Identity OAuth2 token endpoint", exception);
            }
            if (token == null || token.accessToken() == null || token.accessToken().isBlank()) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Identity did not issue a Quotation Service access token");
            }
            long ttl = token.expiresIn() == null ? 240 : Math.max(30, token.expiresIn());
            cachedToken = new CachedToken(token.accessToken(), Instant.now().plusSeconds(ttl));
            return token.accessToken();
        }
    }

    private ResponseStatusException upstreamFailure(String service, Exception cause) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                service + " authorization/verification is unavailable; quotation operation was rejected", cause);
    }

    private static String stripSlash(String value) {
        if (value == null || value.isBlank()) return "";
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private record CachedToken(String value, Instant expiresAt) {}
    private record TokenResponse(String access_token, Long expires_in) {
        String accessToken() { return access_token; }
        Long expiresIn() { return expires_in; }
    }
    public record RepairRequestContext(UUID repairRequestId, UUID customerId, String status) {}
    private record Eligibility(UUID repairRequestId, UUID providerId, boolean eligible) {}
    private record ProviderIdentity(UUID providerId) {}
}
