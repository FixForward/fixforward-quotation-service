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

For PostgreSQL and Docker:

```powershell
mvn -B clean package -DskipTests
docker compose up --build --detach
docker compose ps
Invoke-RestMethod http://localhost:8085/actuator/health
```

Flyway creates the quotation tables on first startup. PostgreSQL is exposed on host port 55435.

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

Set `baseUrl` to `http://localhost:8085`, import the collection, select the local environment, and run health, create, retrieve, analysis, status, accept and comparison in that order. Use IDs returned by create for later requests.

## Troubleshooting

```powershell
docker compose logs -f quotation-service
docker compose logs -f quotation-postgres
docker compose down
```

If port 8085 is busy, change the host mapping and use the same URL in Postman. Add a new Flyway migration instead of editing an already-applied migration.
