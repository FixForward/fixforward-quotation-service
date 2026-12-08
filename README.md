# fixforward-quotation-service
Quotation management microservice for FixForward, responsible for provider quotations, itemised quotation items, labour and parts charges, quotation status, quotation comparison and customer acceptance.

## Quick start

```powershell
mvn -B clean verify
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
# Edit .env: set the shared JWT_SECRET and dedicated Quotation OAuth2 client credentials.
docker compose up --build --detach
Invoke-RestMethod http://localhost:8085/actuator/health
```

See [docs/DEVELOPER_GUIDE.md](docs/DEVELOPER_GUIDE.md) for the API workflow, Postman steps, database migration details, Docker commands, CI checks and pull request workflow.


## K5 ownership and authorization

Quotation submission resolves the Provider Service profile UUID using the original authenticated provider JWT at \`GET /api/providers/me\`. It does not confuse Identity \`userId\` with the provider-profile ID. The request body must not contain \`providerId\` or \`customerId\`. Before persistence, Quotation Service verifies that the repair request is \`READY_FOR_MATCHING\`, obtains the customer owner from the Repair Request Service snapshot, and confirms that the provider profile is in Matching Service's persisted candidate set. Internal reads use a dedicated Identity OAuth2 client-credentials identity and \`matching.read\`; the service fails closed if an upstream check is unavailable.

Customer quotation list/detail/analysis/acceptance operations are scoped to the authenticated customer \`userId\`. Provider detail/cancellation operations are scoped to the authoritative Provider Service profile UUID. See [K5 Ownership Contract](docs/K5_OWNERSHIP_CONTRACT.md) for exact endpoints, roles, and error behavior.

Copy \`.env.example\` to \`.env\` for local Docker Compose. Configure the same Base64 \`JWT_SECRET\` used by Identity/K4 for HS256 customer/provider tokens. Configure the dedicated \`QUOTATION_OAUTH2_CLIENT_ID\` and \`QUOTATION_OAUTH2_CLIENT_SECRET\` registered by Identity Service with \`matching.read\`; do not reuse Matching Service credentials. Set Identity JWKS/token URLs and the Repair Request, Matching and Provider service URLs for the local network.
