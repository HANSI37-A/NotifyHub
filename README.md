# NotifyHub

![CI](https://github.com/<your-github-user>/<your-repo>/actions/workflows/ci.yml/badge.svg)

Event-driven notification platform. Apps call one API; NotifyHub queues the message in RabbitMQ and background workers deliver it. This is the **Week 2** version: everything from Week 1 plus retries with backoff, a dead-letter queue with replay, a stuck-message sweeper, idempotency keys, Redis rate limiting, a signed webhook channel with SSRF protection, and custom metrics. The dashboard and CI/CD come in Week 3.

## Prerequisites

- JDK 21 or newer (JDK 21 LTS recommended), Maven 3.9+ (or run the project from IntelliJ IDEA, which bundles Maven)
- Docker Desktop (Docker Compose v2)
- Optional: VS Code REST Client or IntelliJ HTTP client to run `requests.http`

## Run locally (recommended for development)

```bash
cp .env.example .env                                   # first time only
docker compose up -d postgres rabbitmq redis mailpit   # infrastructure only
cd backend
mvn spring-boot:run                                    # runs API + worker in one process
```

The API listens on http://localhost:8080. Defaults in `application.yml` point at localhost, so no extra environment variables are needed.

| URL | What |
|---|---|
| http://localhost:8080/swagger-ui.html | API docs |
| http://localhost:8080/actuator/health | Health |
| http://localhost:8025 | Mailpit inbox (see delivered emails) |
| http://localhost:15672 | RabbitMQ UI (user and password from `.env`) |

## Run everything in containers

```bash
docker compose up --build
```

This starts `api` (port 8080) and `worker` (management port 8081) as separate containers from the same image.

## Try it

Open `requests.http` and run steps 0 to 6 in order, or use curl:

```bash
# 1. create a tenant (copy the apiKey from the response)
curl -s -X POST localhost:8080/admin/tenants -H 'X-Admin-Token: change-this-admin-token' -H 'Content-Type: application/json' -d '{"name":"Demo"}'

# 2. create a template (copy the id)
curl -s -X POST localhost:8080/v1/templates -H 'X-API-Key: <apiKey>' -H 'Content-Type: application/json' -d '{"name":"hello","channel":"EMAIL","subject":"Hi {{name}}","body":"Stall {{stall}} confirmed"}'

# 3. send a notification
curl -s -X POST localhost:8080/v1/notifications -H 'X-API-Key: <apiKey>' -H 'Content-Type: application/json' -d '{"channel":"EMAIL","recipient":"vendor@example.com","templateId":"<templateId>","variables":{"name":"Nimal","stall":"B12"}}'

# 4. check the status (QUEUED -> PROCESSING -> SENT)
curl -s localhost:8080/v1/notifications/<notificationId> -H 'X-API-Key: <apiKey>'
```

Then open Mailpit (http://localhost:8025) to see the email.

## Tests

```bash
cd backend
mvn test
```

`TemplateRendererTest` and `ApiKeyHasherTest` need nothing. `NotificationFlowIntegrationTest` starts PostgreSQL and RabbitMQ with Testcontainers, so Docker must be running.

## Project layout

```
backend/src/main/java/com/notifyhub/
  config/        RabbitConfig, SecurityConfig, OpenApiConfig, NotifyHubProperties
  common/        error format, exceptions, PageResponse
  security/      API-key filter, admin-token filter, 401 handler
  tenant/        tenants, API keys, hashing, POST /admin/tenants
  template/      templates, Mustache renderer, /v1/templates
  notification/  entities, service, /v1/notifications
  messaging/     message, AFTER_COMMIT publisher, email consumer
  delivery/      ChannelSender interface, EmailSender, DeliveryService
```

## Profiles

- `api`: HTTP endpoints and publishing
- `worker`: RabbitMQ consumers and delivery
- No profile set (local development): both run in one process.

## Week 2: reliability

### How a failure is handled

```
attempt fails
  |-- attempts left?  yes -> status RETRYING -> notifications.retry.<delay> (TTL queue)
  |                                              \-- after the TTL -> back to the channel queue
  \-- no attempts left -> status FAILED -> notifications.dlq (dead-letter queue)
                                              \-- POST /v1/notifications/{id}/retry replays it
```

Defaults: 5 attempts, waiting 10s, 1m, 5m, 15m between them. Configure with `notifyhub.retry.max-attempts`
and `notifyhub.retry.delays` (or the environment variables `NOTIFYHUB_RETRY_MAX_ATTEMPTS` and
`NOTIFYHUB_RETRY_DELAYS`). `delays` needs `max-attempts - 1` entries.

### Other Week 2 features

- **Sweeper:** every 30 seconds, republishes notifications stuck in QUEUED (or RETRYING for too long), which happens if RabbitMQ was down at publish time.
- **Idempotency:** send an `Idempotency-Key` header. Repeating the same request returns the original notification (HTTP 200, header `Idempotent-Replayed: true`). Reusing the key for a different request returns 409.
- **Rate limiting:** a Redis token bucket per tenant (default burst 100, refill 50 per second). Over the limit returns 429 with `Retry-After`. If Redis is down the limiter allows requests (fails open).
- **Webhooks:** register an endpoint, then send notifications with `channel: WEBHOOK` and `recipient: <endpoint id>`. Each request is signed: `X-NotifyHub-Signature: t=<unix>,v1=<hex HMAC-SHA256(secret, t + "." + body)>`. Receivers should reject timestamps older than 5 minutes.
- **SSRF guard:** webhook URLs must be https and must not resolve to private, loopback, link-local or cloud-metadata addresses. Redirects are never followed.
- **Metrics:** `/actuator/prometheus` exposes `notifications_created_total`, `notifications_delivered_total{result}`, `notifications_retried_total`, `notifications_dead_lettered_total`, `notifications_delivery_duration_seconds`.

### Demo: watch the retry and the dead-letter queue

```powershell
docker compose stop mailpit                          # emails now fail
$env:NOTIFYHUB_RETRY_MAX_ATTEMPTS = "3"
$env:NOTIFYHUB_RETRY_DELAYS = "2s,4s"                # fast retries for the demo
mvn spring-boot:run                                  # in the backend folder
```

Send a notification (`requests.http` step 4). Watch its status go QUEUED, PROCESSING, RETRYING, PROCESSING, RETRYING, PROCESSING, FAILED, and open http://localhost:15672 to see one message in `notifications.dlq`. Then:

```powershell
docker compose start mailpit
# POST /v1/notifications/<id>/retry  (requests.http step 10) -> the status becomes SENT
```

### Configuration reference

| Property | Default | Meaning |
|---|---|---|
| `notifyhub.retry.max-attempts` | 5 | Total attempts per notification |
| `notifyhub.retry.delays` | 10s,1m,5m,15m | Wait after each failed attempt |
| `notifyhub.rate-limit.enabled` | true | Turn the limiter on or off |
| `notifyhub.rate-limit.capacity` | 100 | Burst size per tenant |
| `notifyhub.rate-limit.refill-per-second` | 50 | Sustained requests per second per tenant |
| `notifyhub.webhook.timeout` | 5s | Connect and request timeout |
| `notifyhub.webhook.allow-insecure` | false | Allow http URLs (dev only) |
| `notifyhub.webhook.allow-private-addresses` | false | Allow localhost and private IPs (dev only) |
| `notifyhub.sweeper.interval-ms` | 30000 | How often the sweeper runs |
| `notifyhub.sweeper.stuck-after-seconds` | 120 | Age before a QUEUED notification is republished |

### Tests

`mvn test` runs everything. The integration tests share one PostgreSQL, RabbitMQ and Redis started by Testcontainers (Docker must be running) and cover: retry then success, retries exhausted into the DLQ then replay, the sweeper, idempotency (including 8 concurrent requests), signed webhook delivery with a retry, and the Redis token bucket.

### Known limitations

- Failed authentication attempts are not rate limited yet (only authenticated tenants are).
- The SSRF check resolves DNS before sending, but the HTTP client resolves again on connect (DNS-rebinding risk). Production systems pin the resolved IP or use an egress proxy.
- Webhook secrets are stored unencrypted in the database. Encrypt them at rest in production.
- Delivery is at-least-once. A crash between sending and saving SENT can cause one duplicate send.

## Week 3 (part 1): CI, monitoring and load testing

### Continuous integration

`.github/workflows/ci.yml` runs on every push and pull request: it builds and tests the backend with Java 21 (including the Testcontainers integration tests), builds the Docker image, and on `main` publishes the image to GitHub Container Registry. Dependabot (`.github/dependabot.yml`) opens weekly update PRs for Maven, Docker and GitHub Actions. Replace the badge placeholders at the top of this file with your GitHub user and repository name.

### Monitoring with Prometheus and Grafana

```powershell
docker compose up -d postgres rabbitmq redis mailpit        # infrastructure
cd backend; mvn spring-boot:run                              # the app, in another terminal
docker compose --profile monitoring up -d prometheus grafana
```

- Grafana: http://localhost:3001 (user `admin`, password `admin` unless `GF_SECURITY_ADMIN_PASSWORD` is set). The **NotifyHub overview** dashboard is provisioned automatically under the NotifyHub folder.
- Prometheus: http://localhost:9090, then Status, then Targets. `notifyhub-local` should be UP while the app runs on your machine (`notifyhub-api` and `notifyhub-worker` are for container mode and show DOWN otherwise, which is normal).
- The dashboard shows success rate, throughput, retries, dead letters, queue depth, delivery p95, API p95, API status codes and JVM heap.
- RabbitMQ panels need the `rabbitmq_prometheus` plugin. Check http://localhost:15692/metrics. If it does not load, enable the plugin and restart RabbitMQ.
- `/actuator/**` is open for convenience. In production, keep it on an internal network or protect it.

### Load test (k6)

Start the app with a higher rate limit so the limiter does not answer 429:

```powershell
$env:NOTIFYHUB_RATE_LIMIT_CAPACITY = "5000"
$env:NOTIFYHUB_RATE_LIMIT_REFILL_PER_SECOND = "2000"
mvn spring-boot:run
```

Then, in another terminal (no k6 install needed, uses Docker):

```powershell
docker run --rm -i -v ${PWD}/load-tests:/scripts -e BASE_URL=http://host.docker.internal:8080 -e RATE=50 -e DURATION=30s grafana/k6 run /scripts/create-notification.js
```

Watch the Grafana dashboard while it runs. k6 prints the request rate and p95 latency, and at the end the number of notifications in each status (QUEUED, SENT, FAILED, ...). Record your numbers here:

| Run | Rate | Duration | API p95 | Error rate | Sent after drain | Notes |
|---|---|---|---|---|---|---|
| 1 | 50/s | 30s | ? | ? | ? | |

### Project layout additions

```
.github/workflows/ci.yml     CI pipeline
.github/dependabot.yml       dependency update PRs
infra/prometheus/            Prometheus scrape config
infra/grafana/               provisioned datasource and the NotifyHub dashboard
load-tests/                  k6 scripts
```
