# fixforward-quotation-service
Quotation management microservice for FixForward, responsible for provider quotations, itemised quotation items, labour and parts charges, quotation status, quotation comparison and customer acceptance.

## Quick start

```powershell
mvn -B clean verify
docker compose up --build --detach
Invoke-RestMethod http://localhost:8085/actuator/health
```

See [docs/DEVELOPER_GUIDE.md](docs/DEVELOPER_GUIDE.md) for the API workflow, Postman steps, database migration details, Docker commands, CI checks and pull request workflow.
