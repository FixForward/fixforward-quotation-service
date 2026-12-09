# K5 quotation ownership and authorization contract

## Authoritative ownership

- Identity Service issues HS256 customer/provider access JWTs and separate RS256 machine tokens. Quotation Service validates user tokens using the shared HS256 secret and validates machine tokens using Identity JWKS, issuer, internal-service audience and expiry. It never treats the machine token as a user identity.
- The provider profile UUID is resolved from the verified provider access token through Provider Service `GET /api/providers/me`, which maps the JWT subject/email to the authoritative provider profile and returns only the minimal `providerId` field (no provider contact/address data). The Identity `userId` claim is not assumed to equal the provider profile UUID. The create request does not accept `providerId` or `customerId`.
- Repair Request Service is authoritative for the repair request and its customer owner. Before persistence, Quotation Service obtains a dedicated Identity OAuth2 client-credentials token and calls `GET /internal/v1/repair-requests/{repairRequestId}/matching-snapshot`.
- Repair Request Service returns its persisted `customerId` and current status only for a request that is `READY_FOR_MATCHING`. Quotation Service never accepts a customer owner supplied by the provider.
- Matching Service is authoritative for provider eligibility. Quotation Service calls `GET /internal/v1/matching/repair-requests/{repairRequestId}/providers/{providerId}` using the same machine token. HTTP 200 is returned only when the provider is in the persisted `MATCHED` candidate list. Otherwise the provider is denied.
- Both internal services validate the RS256 Identity token, issuer, `fixforward-internal-services` audience, expiry and `matching.read` scope. Customer/provider APIs validate the separate HS256 user token and role claims. The Quotation client has its own client ID and secret; it does not reuse Matching Service credentials.

## Public API behavior

### Submit a quotation

`POST /api/v1/quotations` requires `ROLE_PROVIDER`.

Request body:
```json
{
  "repairRequestId": "11111111-1111-4111-8111-111111111111",
  "currency": "EUR",
  "items": [
    {"kind":"PART","description":"Replacement pump","quantity":1,"unitPrice":120},
    {"kind":"LABOUR","description":"Installation","quantity":1,"unitPrice":45}
  ]
}
```

No `providerId` or `customerId` is accepted. The provider owner comes from JWT; customer owner comes from Repair Request Service. The request must be ready for matching and the provider must appear in the matching result. If either upstream check fails or is unavailable, Quotation Service fails closed and does not persist a quotation.

### Read and compare

- Customer list: `GET /api/v1/quotations?repairRequestId={id}` requires `ROLE_CUSTOMER`; Repair Request Service is consulted and the request owner must equal the JWT `userId`.
- Detail: `GET /api/v1/quotations/{id}` allows customer or provider role but returns the record only when the JWT `userId` matches the stored `customerId` or `providerId`, respectively.
- Cross-owner access returns 404 to avoid disclosing whether another user's quotation exists.

### Analyze and accept

- AI analysis: `POST /api/v1/quotations/{id}/analysis` requires the owning customer.
- Acceptance: `POST /api/v1/quotations/{id}/accept` requires the owning customer and only accepts a `SUBMITTED` quotation. Other accepted quotations for the same repair request are rejected in the same service transaction.
- Provider status update: `PATCH /api/v1/quotations/{id}/status` requires the owning provider and currently permits only `CANCELLED`. Providers cannot accept a quotation on behalf of the customer.

## Failure behavior

- Unknown or non-owned quotation: 404.
- Repair request not ready: 409.
- Provider not present in matching candidates: 403.
- Missing/invalid caller identity: 401.
- Internal Identity, Repair Request or Matching dependency unavailable: 503; no write is performed.
- Invalid request DTO: 400.

## Verification

The test suite covers JWT-derived provider/customer IDs, request body owner-ID removal, non-ready repair request rejection, provider eligibility rejection, customer/provider cross-owner isolation, customer-only acceptance, provider-only cancellation, calculation totals and AI analysis authorization.

Live Postman execution still requires configured Identity Quotation client credentials, running Identity + Repair Request + Matching + Quotation services, a READY_FOR_MATCHING repair request with a persisted MATCHED result, and a provider UUID present in that result.
