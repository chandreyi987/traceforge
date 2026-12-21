# TraceForge architecture

TraceForge is a Spring Boot modular monolith. Packages are grouped by business capability; a module owns its REST endpoints, application rules, domain model and persistence. PostgreSQL is the source of truth. The first version uses synchronous HTTP ingestion and runs detection in the same transaction as batch ingestion so incidents and their evidence cannot be lost after a successful ingest response.

```mermaid
flowchart LR
  A[Instrumented services] -->|HTTP span batches, W3C context| T[Telemetry API]
  T --> DB[(PostgreSQL)]
  T --> D[Detection and intelligence]
  D --> I[Incidents and evidence]
  R[Registry API] --> DB
  U[Identity API] --> DB
  I --> DB
  DB --> Q[Query APIs]
  Q --> W[React dashboard]
  S[Demo scenario: User → Order → Payment] --> T
```

```mermaid
erDiagram
 ORGANIZATION ||--o{ ORGANIZATION_MEMBER : has
 USER ||--o{ ORGANIZATION_MEMBER : joins
 ORGANIZATION ||--o{ PROJECT : owns
 PROJECT ||--o{ SERVICE : contains
 SERVICE ||--o{ ENDPOINT : exposes
 PROJECT ||--o{ DETECTION_POLICY : configures
 TRACE ||--o{ SPAN : contains
 SERVICE ||--o{ SPAN : executes
 PROJECT ||--o{ TELEMETRY_EVENT : receives
 ORGANIZATION ||--o{ INCIDENT : scopes
 INCIDENT ||--o{ INCIDENT_EVIDENCE : supported_by
 INCIDENT ||--o{ INCIDENT_EVENT : changes
 SERVICE ||--o{ SERVICE_DEPENDENCY : caller
```

## Failure hypothesis

The detector evaluates recent persisted observations in each configured window together with the current accepted batch, deduplicated by span ID. A service becomes a candidate if its window mean duration reaches a project detection policy (default 1,000 ms), at least 25% of spans return HTTP 5xx, or its mean is twice a prior one-day mean with at least five historical observations. Project alert rules map latency/error values to severity. If a parent service is slow alongside an anomalous child, the child is ranked as the more likely source and related spans are attached as affected evidence. The diagnosis explicitly describes a hypothesis.

A separate scheduled monitor checks each registered service's latest telemetry timestamp against its project downtime policy (default 300 seconds). It opens one active downtime-suspicion incident per service and records the silence interval as evidence. A lack of telemetry may indicate an idle or uninstrumented process, so this is an operational signal rather than proof that a process is down.

When a batch includes a child span whose parent was stored in an earlier batch, ingestion validates tenant/project and trace consistency, records the dependency edge, and loads at most 5,000 recent spans across the batch's traces for failure correlation. If an untraced child has a stored parent and no explicit trace ID, it inherits the parent's trace ID. Trace lookup is capped at 1,000 recent spans per trace to bound query size.

The demo is intentionally deterministic: it creates User, Order and Payment service records and writes correlated spans through the same telemetry storage path. The degraded run assigns a 4.5 second / 503 Payment span and a slow Order parent span. Demo metrics are labelled as simulated; the dashboard otherwise queries stored telemetry.

Incidents remain open until acknowledged/resolved by a member. A later detection for the same root service reuses the active incident and can escalate its severity. Evidence has a database uniqueness key per incident, evidence kind, and referenced span/service so reloaded trace context does not create duplicate rows.

## Security boundaries

Authentication returns a 24-hour HMAC-signed bearer token. Passwords use BCrypt. Every organization-scoped query checks an organization membership before returning records. Resource lookup is constrained by tenant. The initial role model stores OWNER, ADMIN and MEMBER; a later authorization hardening pass should apply role-specific write policies to all registry and incident operations, rotate tokens, and support token revocation.

## Data handling

Telemetry batches require an idempotency key unique within an organization. TraceForge parses W3C `traceparent` in the tracing package and converts its 128-bit trace ID to a UUID. The W3C 64-bit parent span ID is embedded in the low 64 bits of the UUID span key when the body does not supply a parent. If a body trace ID and header trace ID are both present, they must match. `tracestate` is accepted only with a valid traceparent and retained with the trace. Detection uses PostgreSQL grouped aggregates for latency/error windows and baselines, supported by project/service/time indexes, instead of loading a project's full event history into application memory. This learning/demo deployment has no automatic retention deletion yet; set a retention policy before collecting production traffic.
