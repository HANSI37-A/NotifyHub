# NotifyHub

Event-driven notification platform. Apps call one API; NotifyHub queues the message in RabbitMQ and background workers deliver it. This is the **Week 1** version: tenants and API keys, templates, queued email delivery, and status tracking. Retries, dead-letter queue, idempotency, rate limiting, webhooks, and the dashboard come in later weeks.

## Prerequisites

- JDK 21, Maven 3.9+ (or run the project from IntelliJ IDEA, which bundles Maven)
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
