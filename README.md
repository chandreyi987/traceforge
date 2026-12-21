# TraceForge

![TraceForge CI](https://github.com/chandreyi987/traceforge/actions/workflows/ci.yml/badge.svg)

TraceForge is a Java backend monitoring and failure intelligence portfolio project. It collects service spans, preserves trace relationships, detects slow/erroring services, and opens incidents with concrete evidence. Its React dashboard reads real stored measurements; the optional demo scenario writes clearly simulated User → Order → Payment spans so the incident path can be exercised locally.

> This is a local development and portfolio system. The initial authentication token design and synchronous detection path are deliberately small and should not be used to protect a public production deployment without a security and load review.

## Stack

- Java 25, Spring Boot 4.2.0, Spring Security, Spring Data JPA/Hibernate
- PostgreSQL 18.7, Flyway migrations
- Maven 3.10.3 through the included `mvnw` scripts
- React 19.2, Vite, Recharts
- JUnit Jupiter, Spring Boot Test, Mockito through Spring Boot Test, Testcontainers 2.x dependencies
- Docker Compose

Backend source is under `backend/src/main/java/com/traceforge`, organized by `identity`, `telemetry`, `incidents`, `demo`, `security`, and `shared` capabilities. The database schema is versioned under `backend/src/main/resources/db/migration`. The API contract is in [`docs/openapi.yaml`](docs/openapi.yaml), with design notes and Mermaid diagrams in [`docs/architecture.md`](docs/architecture.md).

## Run with Docker

Requirements: Docker Desktop with Compose support.

```powershell
Copy-Item .env.example .env
# Edit .env: set a private DATABASE_PASSWORD and a random TRACEFORGE_AUTH_SECRET of at least 32 characters.
docker compose up --build
```

Open <http://localhost:3000>. The organization selector lists every workspace your account belongs to. PostgreSQL stays in the named `traceforge-pg` volume. To stop the stack, run `docker compose down`. To delete local database state too, run `docker compose down -v`.

## Run without Docker

Requirements: JDK 25, Node 24+, npm, PostgreSQL 18.7.

Create a local database and user, then set environment variables in PowerShell:

```powershell
$env:DATABASE_URL = 'jdbc:postgresql://localhost:5432/traceforge'
$env:DATABASE_USERNAME = 'traceforge'
$env:DATABASE_PASSWORD = 'your-local-password'
$env:TRACEFORGE_AUTH_SECRET = 'use-a-random-secret-of-at-least-32-characters'
cd backend
.\mvnw.cmd spring-boot:run
```

In another terminal:

```powershell
cd frontend
npm install
npm run dev
```

Open the URL printed by Vite (normally <http://localhost:5173>). Vite proxies `/api` to port 8080. For a production-like local UI build, `npm run build` creates `frontend/dist`.

## Demonstrate failure intelligence

1. Register an account and organization from the dashboard. Passwords must contain at least 12 characters.
2. Select **Simulate payment failure** in the dashboard.
3. TraceForge creates a demo project if one does not exist, registers User Service, Order Service, and Payment Service, and stores a three-span correlated trace.
4. Open Incidents. The Payment incident includes the 4,500 ms / HTTP 503 Payment span and the correlated Order span, a heuristic confidence estimate, and an explanation that this is a hypothesis.
5. Open Traces to inspect the returned trace ID, span timing, parent/child relationships, status codes, and stored `tracestate`.

Use **Run healthy request** to record a normal trace without opening a new incident. Simulation numbers are fixture behavior for exercising the feature, clearly labelled as simulated; they are not used by the telemetry dashboard unless stored by running the demo.

## API quick start

Register:

```http
POST /api/auth/register
Content-Type: application/json

{"email":"dev@example.com","password":"a-long-local-password","organizationName":"Example Engineering"}
```

The response contains `accessToken`, `userId`, and `organizationId`. Send `Authorization: Bearer <accessToken>` on authenticated calls. Create a project with `POST /api/organizations/{organizationId}/projects`, then create a service with `POST /api/projects/{projectId}/services`, then register routes with `POST /api/services/{serviceId}/endpoints`. Owners and admins can add organization members and manage registry resources; members can read and investigate telemetry and incidents.

Ingest span batches with `POST /api/telemetry/batches`, `X-Organization-Id`, and a unique `Idempotency-Key` header. The body contains a project ID and up to 500 spans; each span needs IDs, service, operation, timestamp, duration, and HTTP status. A W3C `traceparent` header supplies the 128-bit trace ID and, when a span has no explicit parent, its 64-bit parent span ID. TraceForge stores that W3C span ID in the low 64 bits of its UUID span key. Alternatively a span can carry a `traceId`. `tracestate` is retained on the trace. Repeating a batch key returns a duplicate acknowledgement without creating duplicate rows. See the OpenAPI document for the full shape.

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `PORT` | `8080` | HTTP server port |
| `DATABASE_URL` | local PostgreSQL URL | JDBC URL |
| `DATABASE_USERNAME` | `traceforge` | Database user |
| `DATABASE_PASSWORD` | required | Local database password; set in `.env` and keep it private |
| `TRACEFORGE_AUTH_SECRET` | required | HMAC signing key, minimum 32 characters; set locally and never commit a real key |
| `TRACEFORGE_DETECTION_DOWNTIME_CHECK_MS` | `60000` | How often the scheduled service telemetry-silence monitor runs |

No real credentials belong in Git. Copy `.env.example` and change its values for local use.

## Tests and build

```powershell
cd backend
.\mvnw.cmd test
```

Some integration test profiles may require Docker for Testcontainers. Frontend check:

```powershell
cd frontend
npm install
npm run build
```

Health probe: `GET /actuator/health`.

## Current implementation boundaries

- Organization membership is checked for organization-scoped reads and writes. Owners and admins can modify registry resources; only owners can add admins. Incident acknowledgement/resolution is available to organization members.
- Batch ingestion and latency/error threshold evaluation are synchronous. Detection windows combine persisted recent events with the incoming trace batch; historical latency comparison uses the prior day after five observations. Alert rules map observed latency/error values to severity. A scheduled monitor checks registered services for missing telemetry against each project's downtime policy and opens a deduplicated downtime-suspicion incident with silence evidence. Telemetry silence can also mean an uninstrumented or idle service, so the incident is not proof of process failure.
- Active incidents are reused for the same root service, severity can escalate as evidence strengthens, and evidence references are unique per incident to avoid repeats when stored trace context is reloaded.
- Trace parent/child links and service dependencies are persisted across ingestion batches. Root-cause ranking loads at most 5,000 recent spans across the current batch's traces and uses a transparent heuristic based on a slow/erroring service and its correlated children, not a causal proof. Trace lookup returns at most 1,000 recent spans per trace.
- The first W3C integration reads `traceparent` and retains `tracestate`; full OTLP protobuf/JSON protocol support and SDK auto-instrumentation are not yet implemented.
- The deployment uses a development Compose configuration. TLS, secret management, telemetry retention, rate limiting, token revocation, and production deployment hardening need a separate pass.

These boundaries are visible so the demo does not claim unfinished capabilities as production-ready features.
