package com.fixforward.quotation.api;

import com.fixforward.quotation.domain.QuotationStatus;
import com.fixforward.quotation.service.QuotationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/quotations")
public class QuotationController {
    private final QuotationService service;

    public QuotationController(QuotationService service) { this.service = service; }

    @PostMapping
    public ResponseEntity<QuotationResponses.Detail> create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody QuotationRequests.Create request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(request, authenticatedUserId(jwt)));
    }

    @GetMapping("/{id}")
    public QuotationResponses.Detail get(
            @PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return service.get(id, authenticatedUserId(jwt), hasRole(jwt, "ROLE_CUSTOMER"));
    }

    @GetMapping(params = "repairRequestId")
    public List<QuotationResponses.Detail> forRequest(
            @RequestParam UUID repairRequestId, @AuthenticationPrincipal Jwt jwt) {
        return service.forRequest(repairRequestId, authenticatedUserId(jwt));
    }

    @PatchMapping("/{id}/status")
    public QuotationResponses.Detail status(
            @PathVariable UUID id, @Valid @RequestBody QuotationRequests.Status request,
            @AuthenticationPrincipal Jwt jwt) {
        return service.providerStatus(id, request.status(), authenticatedUserId(jwt));
    }

    @PostMapping("/{id}/analysis")
    public QuotationResponses.Detail analysis(
            @PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return service.analysis(id, authenticatedUserId(jwt));
    }

    @PostMapping("/{id}/accept")
    public QuotationResponses.Detail accept(
            @PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return service.accept(id, authenticatedUserId(jwt));
    }

    private UUID authenticatedUserId(Jwt jwt) {
        if (jwt == null || !(jwt.getClaims().get("userId") instanceof String userId)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Authenticated userId claim is missing");
        }
        try {
            return UUID.fromString(userId);
        } catch (IllegalArgumentException exception) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Authenticated userId claim is invalid");
        }
    }

    private boolean hasRole(Jwt jwt, String expectedRole) {
        Object roles = jwt.getClaims().get("roles");
        if (roles instanceof List<?> values) return values.contains(expectedRole);
        return expectedRole.equals(roles);
    }
}
