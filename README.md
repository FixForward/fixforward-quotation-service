# fixforward-quotation-service
Quotation management microservice for FixForward, responsible for provider quotations, itemised quotation items, labour and parts charges, quotation status, quotation comparison and customer acceptance.

## Quick start

```powershell
mvn -B clean verify
docker compose up --build --detach
Invoke-RestMethod http://localhost:8085/actuator/health
```

See [docs/DEVELOPER_GUIDE.md](docs/DEVELOPER_GUIDE.md) for the API workflow, Postman steps, database migration details, Docker commands, CI checks and pull request workflow.


## K5 ownership and authorization

Quotation submission derives the provider owner from the verified provider JWT and the customer owner from the Repair Request Service's persisted repair-request snapshot. The request body must not contain `providerId` or `customerId`. Before persistence, Quotation Service verifies that the repair request is `READY_FOR_MATCHING` and that the authenticated provider is in the Matching Service's persisted candidate set. These internal reads use a dedicated Identity OAuth2 client-credentials identity and the `matching.read` scope. The service fails closed if either upstream check is unavailable.

Customer quotation list/detail/analysis/acceptance operations are scoped to the authenticated customer's `userId`. Provider detail/cancellation operations are scoped to the authenticated provider's `userId`. See [K5 Ownership Contract](docs/K5_OWNERSHIP_CONTRACT.md) for exact endpoints, roles, and error behavior.

Configure the Quotation Service machine identity using `QUOTATION_OAUTH2_CLIENT_ID` and `QUOTATION_OAUTH2_CLIENT_SECRET`. Identity Service must register this dedicated client with the `matching.read` scope. Configure `IDENTITY_TOKEN_URI`, `REPAIR_REQUEST_SERVICE_URL`, and `MATCHING_SERVICE_URL` for the local service addresses. Do not reuse Matching Service credentials.
