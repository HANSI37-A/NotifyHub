# NotifyHub

NotifyHub is an event-driven, multi-tenant notification platform. Client applications submit notification requests over a REST API; NotifyHub persists them in PostgreSQL, publishes delivery jobs to RabbitMQ after the database transaction commits, and delivers **Email** and signed **Webhook** notifications asynchronously via background workers.

It also includes a **Next.js web dashboard** (`dashboard/`) for inspecting notification statuses, delivery attempt timelines, templates, and webhook endpoints, as well as a **Prometheus + Grafana** monitoring stack and **k6** load tests.

---

## Tech Stack & Tools

| Tool / Component | Role in NotifyHub |
|---|---|
| **Java 21 & Spring Boot 3.4.5** | Backend API and background worker (`api` and `worker` Spring profiles) |
| **PostgreSQL 16 & Flyway** | Persistent storage for tenants, API keys, templates, webhook endpoints, notifications, and delivery attempts (`V1__init.sql`) |
| **RabbitMQ 3.13** | Message broker routing `email` and `webhook` jobs, TTL-based retry queues, and the dead-letter queue (`notifications.dlq`) |
| **Redis 7** | Atomic per-tenant token bucket rate limiting via Lua script (`RedisTokenBucket`) |
| **Mailpit** | Local fake SMTP server (`1025`) and web inbox (`8025`) for testing email delivery |
| **Mustache (`compiler`)** | Renders notification `subject` and `body` templates with request variables |
| **Next.js 15 (App Router) & TypeScript** | Web dashboard (`dashboard/`) with strict TypeScript and server-side `/api/*` proxy routes |
| **Tailwind CSS, TanStack Query, Recharts, Zod** | Dashboard styling, 5-second polling & caching, status bar chart, and runtime API response validation |
| **Prometheus & Grafana** | Metrics scraping (`/actuator/prometheus`, RabbitMQ `15692`) and provisioned **NotifyHub overview** dashboard (`3001`) |
| **k6** | Load testing (`load-tests/create-notification.js`) against `POST /v1/notifications` |
| **Testcontainers & JUnit 5** | Integration tests spinning up real PostgreSQL, RabbitMQ, and Redis Docker containers |
| **Vitest & Testing Library** | Frontend component tests for `StatusBadge`, `AttemptTimeline`, and `ReplayButton` |
| **GitHub Actions** | CI pipeline (`.github/workflows/ci.yml`) running backend tests, dashboard lint/test/build, and Docker image builds |

---

## Architecture

```mermaid
flowchart LR
  User["Browser / Client"] -->|"Port 3000 (httpOnly cookie)"| Dash["Next.js Dashboard (dashboard/)"]
  Dash -->|"/api/* proxy (X-API-Key)"| API["Spring Boot API (:8080)"]
  Client["API Client"] -->|"X-API-Key / X-Admin-Token"| API

  API -->|"Token bucket check"| Redis["Redis 7 (:6379)"]
  API -->|"Save notification"| PG["PostgreSQL 16 (:5432)"]
  API -->|"AFTER_COMMIT publish"| RMQ["RabbitMQ (:5672)"]

  RMQ -->|"notifications.email / webhook"| Worker["Spring Boot Worker"]
  Worker -->|"Update status & attempts"| PG
  Worker -->|"Email"| Mailpit["Mailpit SMTP (:1025)"]
  Worker -->|"Signed HTTP POST"| Hook["External Webhook"]
  Worker -->|"On failure (TTL queue)"| RMQ
  Worker -->|"Exhausted retries"| DLQ["notifications.dlq"]

  Prom["Prometheus (:9090)"] -->|"Scrape :8080 & :15692"| API
  Prom -->|"Scrape RabbitMQ"| RMQ
  Grafana["Grafana (:3001)"] --> Prom
```

### How It Works

1. **Tenant & Auth**: An admin creates a tenant via `POST /admin/tenants` (`X-Admin-Token`). NotifyHub generates an API key, hashes it with a pepper (`API_KEY_PEPPER`), and returns the raw key once. Tenant endpoints (`/v1/**`) authenticate via `X-API-Key` in `ApiKeyAuthFilter`.
2. **Rate Limiting**: `RateLimitFilter` runs after `ApiKeyAuthFilter` and checks a per-tenant token bucket in Redis (`RedisTokenBucket`). Exceeding the limit returns `429` with `Retry-After`. If Redis is unavailable, the limiter fails open.
3. **Notification Ingestion & Idempotency**: `NotificationController` delegates to `NotificationService` and `NotificationWriter`. If an `Idempotency-Key` header is supplied, a unique index `(tenant_id, idempotency_key)` prevents duplicate sends; repeating the same request returns `200 OK` with `Idempotent-Replayed: true`, while reusing the key with different data returns `409 Conflict`.
4. **Transactional Outbox Event**: `NotificationWriter` flushes the `QUEUED` row to PostgreSQL and publishes a Spring `NotificationCreatedEvent`. `NotificationPublisher` listens with `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` so messages are only sent to RabbitMQ after the DB commit succeeds.
5. **Delivery & Retries**:
   - `EmailConsumer` and `WebhookConsumer` listen on `notifications.email` and `notifications.webhook`.
   - `DeliveryService` loads the template, renders it with `TemplateRenderer` (Mustache), and delegates to `EmailSender` or `WebhookSender`.
   - On failure, `RetryPolicy` schedules a retry through a per-delay RabbitMQ TTL exchange/queue (`notifications.retry.<ms>ms`) that dead-letters back to `notifications.exchange` with the original routing key.
   - When `max-attempts` is exhausted, status becomes `FAILED` and the message moves to `notifications.dlq`. A `FAILED` notification can be replayed via `POST /v1/notifications/{id}/retry`.
6. **Stuck-Message Sweeper**: `StuckNotificationSweeper` runs on a schedule (every 30s by default) using `SELECT ... FOR UPDATE SKIP LOCKED` to republish `QUEUED` or stale `RETRYING` notifications if RabbitMQ was down during initial publish.

---

## Key Design Decisions

- **Profiles (`api` & `worker`)**: Run together in one process for local development (`default: api,worker`), or separately in Docker (`api` on `8080`, `worker` on `8081`).
- **Webhook Security**:
  - `HmacSigner` signs payloads with `X-NotifyHub-Signature: t=<unix>,v1=<hex HMAC-SHA256(secret, t + "." + body)>`.
  - `SsrfGuard` enforces `https://` (unless `allow-insecure=true` in dev/test), rejects embedded credentials, blocks loopback/private/link-local/reserved IPs, and disables HTTP redirects.
  - Webhook secrets are returned once on creation and never exposed in list endpoints or the dashboard.
- **Dashboard Security (BFF Pattern)**: The Next.js dashboard never exposes the tenant API key to browser JavaScript. Login (`POST /api/auth/login`) validates the key against `GET /v1/templates` and stores it in an `httpOnly`, `sameSite=strict` cookie. All browser requests go to `/api/*` Next.js route handlers, which attach `X-API-Key` server-side.

---

## Project Structure

```text
notifyhub/
├── .github/workflows/ci.yml   # CI: backend tests, dashboard lint/test/build, Docker build
├── backend/                   # Spring Boot 3.4.5 application (Java 21, Maven)
│   ├── src/main/java/com/notifyhub/
│   │   ├── common/            # ApiError, GlobalExceptionHandler, exceptions, PageResponse
│   │   ├── config/            # RabbitConfig, SecurityConfig, OpenApiConfig, *Properties
│   │   ├── delivery/          # ChannelSender, DeliveryService, EmailSender, WebhookSender
│   │   ├── messaging/         # EmailConsumer, WebhookConsumer, NotificationPublisher, RetryPolicy, Sweeper
│   │   ├── metrics/           # NotificationMetrics (Micrometer counters & timers)
│   │   ├── notification/      # Notification, DeliveryAttempt, NotificationService, Writer, Controller
│   │   ├── ratelimit/         # RedisTokenBucket, RateLimitFilter
│   │   ├── security/          # ApiKeyAuthFilter, AdminTokenFilter, JsonAuthEntryPoint
│   │   ├── template/          # Template, TemplateRenderer, TemplateService, TemplateController
│   │   ├── tenant/            # Tenant, ApiKey, ApiKeyHasher, TenantService, AdminController
│   │   └── webhook/           # WebhookEndpoint, HmacSigner, SsrfGuard, WebhookEndpointController
│   └── src/main/resources/
│       ├── application.yml
│       └── db/migration/V1__init.sql
├── dashboard/                 # Next.js 15 web dashboard (port 3000)
│   ├── src/app/               # /login, /overview, /notifications, /notifications/[id], /templates, /webhooks, /api/*
│   ├── src/components/        # AppShell, StatusBadge, AttemptTimeline, ReplayButton, ToastProvider
│   └── src/lib/               # Zod schemas, server proxy helper, client API wrapper
├── infra/
│   ├── prometheus/            # prometheus.yml scrape config
│   └── grafana/               # Provisioned Prometheus datasource & NotifyHub overview dashboard
├── load-tests/                # k6 load test script (create-notification.js)
├── docker-compose.yml         # Postgres, RabbitMQ, Redis, Mailpit, API, Worker, Prometheus, Grafana
├── requests.http              # Step-by-step HTTP requests for manual testing
└── .env.example               # Sample environment variables
```

---

## Quick Start

### Prerequisites

- **JDK 21+** and **Maven 3.9+**
- **Node.js 20+** and **npm 10+**
- **Docker Desktop** (Docker Compose v2)

### 1. Start Infrastructure

```powershell
cp .env.example .env                                   # first time only
docker compose up -d postgres rabbitmq redis mailpit
```

### 2. Run the Backend (`http://localhost:8080`)

```powershell
cd backend
mvn spring-boot:run
```

### 3. Run the Dashboard (`http://localhost:3000`)

```powershell
cd dashboard
npm install
npm run dev
```

Open [http://localhost:3000](http://localhost:3000) and sign in with a tenant API key.

### 4. Run Everything in Docker (Optional)

```powershell
docker compose up --build
```

### Useful Local URLs

| URL | Purpose |
|---|---|
| `http://localhost:3000` | NotifyHub Web Dashboard |
| `http://localhost:8080/swagger-ui.html` | OpenAPI / Swagger UI |
| `http://localhost:8080/actuator/health` | Health check |
| `http://localhost:8080/actuator/prometheus` | Prometheus metrics |
| `http://localhost:8025` | Mailpit web inbox |
| `http://localhost:15672` | RabbitMQ management UI |
| `http://localhost:9090` | Prometheus UI (with `--profile monitoring`) |
| `http://localhost:3001` | Grafana UI (`admin` / `admin`, with `--profile monitoring`) |

---

## Testing Commands

### Backend Tests (Unit + Testcontainers Integration)

Docker must be running for the PostgreSQL, RabbitMQ, and Redis Testcontainers integration tests:

```powershell
cd backend
mvn test
```

- **Unit tests**: `ApiKeyHasherTest`, `TemplateRendererTest`, `HmacSignerTest`, `RetryPolicyTest`, `SsrfGuardTest`, `NotificationMetricsTest`
- **Integration tests**: `DeliveryFlowIntegrationTest`, `IdempotencyIntegrationTest`, `RedisTokenBucketIntegrationTest`, `ReliabilityIntegrationTest`, `WebhookIntegrationTest`

Run only unit tests:

```powershell
cd backend
mvn test "-Dtest=ApiKeyHasherTest,TemplateRendererTest,HmacSignerTest,RetryPolicyTest,SsrfGuardTest,NotificationMetricsTest"
```

### Dashboard Tests, Lint & Build

```powershell
cd dashboard
npm run lint     # ESLint
npm test         # Vitest + Testing Library
npm run build    # TypeScript type check + Next.js production build
```

### Manual API Walkthrough

Use `requests.http` or `curl`:

```bash
# 1. Create a tenant (copy the returned apiKey)
curl -s -X POST localhost:8080/admin/tenants \
  -H 'X-Admin-Token: dev-admin-token' \
  -H 'Content-Type: application/json' \
  -d '{"name":"Demo"}'

# 2. Create a template (copy the returned id)
curl -s -X POST localhost:8080/v1/templates \
  -H 'X-API-Key: <apiKey>' \
  -H 'Content-Type: application/json' \
  -d '{"name":"hello","channel":"EMAIL","subject":"Hi {{name}}","body":"Stall {{stall}} confirmed"}'

# 3. Queue a notification (returns 202 Accepted)
curl -s -X POST localhost:8080/v1/notifications \
  -H 'X-API-Key: <apiKey>' \
  -H 'Content-Type: application/json' \
  -d '{"channel":"EMAIL","recipient":"vendor@example.com","templateId":"<templateId>","variables":{"name":"Nimal","stall":"B12"}}'

# 4. Check status & delivery attempts
curl -s localhost:8080/v1/notifications/<notificationId> -H 'X-API-Key: <apiKey>'
```

---

## Monitoring & Load Testing (k6)

Start the monitoring profile:

```powershell
docker compose --profile monitoring up -d prometheus grafana
```

Start the backend with a raised rate limit so k6 does not hit `429`:

```powershell
cd backend
$env:NOTIFYHUB_RATE_LIMIT_CAPACITY = "5000"
$env:NOTIFYHUB_RATE_LIMIT_REFILL_PER_SECOND = "2000"
mvn spring-boot:run
```

Run k6 via Docker (no local k6 install required):

```powershell
docker run --rm -i --add-host=host.docker.internal:host-gateway -v ${PWD}/load-tests:/scripts -e BASE_URL=http://host.docker.internal:8080 -e RATE=50 -e DURATION=30s grafana/k6 run /scripts/create-notification.js
```

### Recorded Load Test Results

| Run | Rate | Duration | API p95 | Error rate | Sent after drain | Notes |
|---|---|---|---|---|---|---|
| 1 | 50/s | 30s | 25.08ms | 0.00% | 510 / 1500 | 984 QUEUED, 7 PROCESSING after 20s drain (worker drains at ~10/s) |
| 2 | 100/s | 30s | 20.69ms | 0.00% | 0 / 3001 | 3001 QUEUED after 20s drain (queue still draining from run 1) |
| 3 | 200/s | 30s | 42.36ms | 0.00% | 0 / 5984 | 5984 QUEUED after 20s drain; 17 dropped iterations; p95 still well under 500ms |

---

## Configuration Reference

| Property | Env Var | Default | Description |
|---|---|---|---|
| `notifyhub.api-key-pepper` | `API_KEY_PEPPER` | `dev-pepper-change-me` | Pepper used when hashing API keys |
| `notifyhub.admin-token` | `BOOTSTRAP_ADMIN_TOKEN` | `dev-admin-token` | Token for `/admin/**` |
| `notifyhub.mail-from` | `MAIL_FROM` | `no-reply@notifyhub.local` | Sender address for emails |
| `notifyhub.retry.max-attempts` | `NOTIFYHUB_RETRY_MAX_ATTEMPTS` | `5` | Total delivery attempts before DLQ |
| `notifyhub.retry.delays` | `NOTIFYHUB_RETRY_DELAYS` | `10s,1m,5m,15m` | Wait after each failed attempt |
| `notifyhub.rate-limit.enabled` | `NOTIFYHUB_RATE_LIMIT_ENABLED` | `true` | Enable Redis token bucket limiter |
| `notifyhub.rate-limit.capacity` | `NOTIFYHUB_RATE_LIMIT_CAPACITY` | `100` | Burst capacity per tenant |
| `notifyhub.rate-limit.refill-per-second` | `NOTIFYHUB_RATE_LIMIT_REFILL_PER_SECOND` | `50` | Sustained req/s per tenant |
| `notifyhub.webhook.timeout` | `NOTIFYHUB_WEBHOOK_TIMEOUT` | `5s` | Webhook connect & request timeout |
| `notifyhub.webhook.allow-insecure` | `NOTIFYHUB_WEBHOOK_ALLOW_INSECURE` | `false` | Allow `http://` webhook URLs (dev/test only) |
| `notifyhub.webhook.allow-private-addresses` | `NOTIFYHUB_WEBHOOK_ALLOW_PRIVATE_ADDRESSES` | `false` | Allow private/loopback webhook IPs (dev/test only) |
| `notifyhub.sweeper.interval-ms` | — | `30000` | Sweeper polling interval |
| `notifyhub.sweeper.stuck-after-seconds` | — | `120` | Age before `QUEUED` rows are republished |
| `NOTIFYHUB_API_URL` *(dashboard)* | `NOTIFYHUB_API_URL` | `http://localhost:8080` | Backend base URL used by Next.js `/api/*` routes |

---

## Known Limitations

- Failed authentication attempts are not rate-limited (only authenticated tenants are).
- `SsrfGuard` resolves DNS before sending, while `HttpClient` resolves again on connect (theoretical DNS-rebinding window; production deployments should pin resolved IPs or use an egress proxy).
- Webhook signing secrets are stored unencrypted in PostgreSQL (encrypt at rest in production).
- Delivery is at-least-once: a crash between sending and persisting `SENT` can result in one duplicate delivery.
