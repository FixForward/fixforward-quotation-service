# FixForward Quotation Service Developer Guide

## Purpose

This service stores provider quotations for a repair request. A quotation has itemised parts and labour, deterministic subtotal, tax and total values, a lifecycle status, comparison data and customer acceptance.

## Build from a clean checkout

```powershell
git clone <repository-url>
cd fixforward-quotation-service
mvn -B clean verify
```

The build compiles Java 21 code, runs tests and produces `target/fixforward-quotation-service-0.0.1-SNAPSHOT.jar`.

## Run locally

```powershell
mvn spring-boot:run
Invoke-RestMethod http://localhost:8085/actuator/health
```

For real AI quotation analysis, configure `AI_SERVICE_BASE_URL` (default `http://localhost:8084`) and `AI_SERVICE_SHARED_TOKEN` on the Quotation Service. The same development token must be configured as `fixforward.security.service-token` in AI Service. This shared-token flow is for local development only; it is not production OAuth2. The AI Service must be running for `POST /api/v1/quotations/{id}/analysis` to succeed.

For PostgreSQL, RabbitMQ and Docker, copy `.env.example` to `.env` and replace its example JWT/RabbitMQ credentials before deployment:

```powershell
Copy-Item .env.example .env
mvn -B clean package -DskipTests
docker compose up --build --detach
docker compose ps
Invoke-RestMethod http://localhost:8085/actuator/health
```

Flyway creates the quotation tables on first startup. PostgreSQL is exposed on host port 55435; RabbitMQ is available to the service on the Compose network. Local RabbitMQ credentials are in `.env.example`.

## API workflow

```powershell
$body = @{ repairRequestId='11111111-1111-4111-8111-111111111111'; providerId='22222222-2222-4222-8222-222222222222'; customerId='33333333-3333-4333-8333-333333333333'; currency='EUR'; items=@(@{kind='PART';description='Replacement pump';quantity=1;unitPrice=120},@{kind='LABOUR';description='Installation';quantity=2;unitPrice=45}) } | ConvertTo-Json -Depth 6
$created = Invoke-RestMethod http://localhost:8085/api/v1/quotations -Method Post -ContentType 'application/json' -Body $body
Invoke-RestMethod "http://localhost:8085/api/v1/quotations/$($created.id)"
Invoke-RestMethod "http://localhost:8085/api/v1/quotations/$($created.id)/analysis" -Method Post
Invoke-RestMethod "http://localhost:8085/api/v1/quotations/$($created.id)/accept" -Method Post
```

`GET /api/v1/quotations?repairRequestId={id}` compares all quotations for a repair request. Status updates use `PATCH /api/v1/quotations/{id}/status` with `{ "status": "REJECTED" }`. Missing IDs return 404 and invalid request fields return 400.

## Calculation rules

Each line total is `quantity × unitPrice`, rounded to two decimal places using half-up rounding. Subtotal is the sum of line totals. Tax is 20 percent of subtotal. Total is subtotal plus tax. These rules are deterministic and tested.

## Pull request workflow

```powershell
git checkout -b feature/k5-quotation-service
git status
mvn -B clean verify
git diff --check
git add .
git commit -m "Implement K5 quotation service"
git push -u origin feature/k5-quotation-service
gh pr create --base main --title "Implement K5 quotation service" --body "Implements quotation persistence, APIs, calculations, acceptance, Docker and CI."
```

GitHub Actions runs Maven verification on every push and pull request. Never commit real tokens or passwords.

## Postman verification

Import `postman/Quotation-Service.postman_collection.json` and `postman/Quotation-Service.local.postman_environment.json`, select the local environment, and run the requests in collection order. The collection covers health, two quotation submissions, comparison, retrieval, AI analysis, status changes, acceptance exclusivity, invalid input (400), and unknown quotation (404). The AI analysis request requires the AI Service to be running and its development shared token to be configured on Quotation Service. The collection does not test production OAuth2.

## Troubleshooting

```powershell
docker compose logs -f quotation-service
docker compose logs -f quotation-postgres
docker compose down
```

If port 8085 is busy, change the host mapping and use the same URL in Postman. Add a new Flyway migration instead of editing an already-applied migration.
