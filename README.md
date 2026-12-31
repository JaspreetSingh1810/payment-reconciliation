# Payment reconciliation

Matches the POS ledger against Adyen webhooks and the daily settlement report, finds every mismatch,
and proposes a fix for each one. Finance approves or rejects; nothing ever calls the PSP or moves money.
No AI: the resolution rules are plain Java, and every proposal is checked against the evidence.

```
Adyen ──► webhook-service :8091 ──► psp-notifications ──► reconciliation-service :8092
          HMAC check per item         (Kafka)               ledger update (idempotent)
                                                            daily job ─► exceptions ─► rules ─► proposal ─► finance approves
```

| Service | Owns | Notes |
| --- | --- | --- |
| webhook-service | nothing (stateless) | Adyen standard-notification format and HMAC, answers `[accepted]` only once Kafka has the event; runs 2 replicas in Kubernetes |
| reconciliation-service | ledger, notifications, settlement lines, exceptions, proposals, finance tasks (database `payments`) | daily reconciliation at 06:00 India time, rules engine, approval API |

## What it shows

- Adyen webhook HMAC: the signing string `pspReference:originalReference:merchantAccountCode:merchantReference:value:currency:eventCode:success`,
  HMAC-SHA256 with the hex key, Base64, compared in constant time
- Idempotent processing: unique `(psp_reference, event_code)`; a batch reconciled twice opens nothing new
- Exceptions and proposals as JPA entities with `@Version`: two finance users deciding the same
  action at once can't both win
- Rules for missed refund webhooks, chargebacks, duplicate captures (till retry), partial captures and
  settlement timing, with an evidence check before any proposal is saved
- Flyway migrations, Prometheus metrics per rule and decision, trace ids from webhook to ledger

## Run it locally

```powershell
docker compose up -d
```

Run `WebhookApplication` and `ReconciliationApplication` from IntelliJ, or:

```powershell
.\mvnw.cmd -pl reconciliation-service spring-boot:run
```

```powershell
.\mvnw.cmd -pl webhook-service spring-boot:run
```

Reconcile yesterday's seeded batch and list the proposals:

```powershell
curl.exe -X POST http://localhost:8092/reconciliation/runs
```

```powershell
curl.exe http://localhost:8092/exceptions
```

Approve one, for example the ORD-1005 amount correction (use its real action id):

```powershell
curl.exe -X POST http://localhost:8092/actions/4/approve -H "Content-Type: application/json" -d '{\"by\":\"finance.ops\",\"note\":\"Partial capture confirmed\"}'
```

```powershell
curl.exe http://localhost:8092/payments/ORD-1005
```

```powershell
curl.exe http://localhost:8092/finance-tasks
```

Send a signed Adyen refund webhook for ORD-1001 (the script signs it exactly as Adyen does):

```powershell
.\samples\send-webhook.ps1
```

```powershell
curl.exe http://localhost:8092/payments/ORD-1001
```

ORD-1001 is now REFUNDED. Send it again and nothing changes. `.\samples\send-webhook.ps1 -Tamper`
changes the amount after signing and gets 401.

To use a real Adyen test account, set `ADYEN_HMAC_KEY` to the HMAC key from the Customer Area and
point the webhook at `/webhooks/adyen`.

## Monitoring

Prometheus on http://localhost:9090 and Grafana on http://localhost:3000 (dashboard **Portfolio >
Services overview**). Business metrics: `recon_exceptions_opened_total{type}`, `recon_proposals_total{rule}`,
`recon_decisions_total{decision,rule}`, `webhook_accepted_total{event}`, `webhook_rejected_total`.

## Tests

```powershell
.\mvnw.cmd verify
```

- `ReconRulesTest`, `ResolverTest`, `AdyenHmacValidatorTest`: plain unit tests
- `AdyenWebhookControllerTest`: the endpoint with Kafka mocked (good signature, bad signature)
- `ReconciliationFlowIT`: real Postgres and Kafka; finds exactly the five seeded problems, proposes the
  right action for each, approval fixes the ledger, duplicate webhooks, concurrent decisions

## Kubernetes (kind)

Same steps as Project 1, with this project's names:

```powershell
kind create cluster --name payments --config k8s/kind-cluster.yaml
```

```powershell
.\mvnw.cmd package -DskipTests
```

```powershell
docker build -t webhook-service:1.0.0 webhook-service
```

```powershell
docker build -t reconciliation-service:1.0.0 reconciliation-service
```

```powershell
kind load docker-image webhook-service:1.0.0 reconciliation-service:1.0.0 --name payments
```

```powershell
kubectl apply -k k8s
```
