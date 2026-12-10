# PulseWatch – Network & Application Experience Monitor

**PulseWatch** is a full-stack website and REST API availability monitoring platform built with **Java 27**, **Spring Boot 4.2.0**, **Spring Data JPA**, **PostgreSQL / H2**, and a responsive **HTML5 / CSS3 / JavaScript + Chart.js** dashboard.

It enables developers and operations teams to register HTTP/HTTPS endpoints, run concurrent automated health checks, measure response latency, detect outages using configurable failure thresholds, automatically open and resolve downtime incidents, and inspect historical uptime analytics.

- **Live Deployment:** https://pulsewatch-2kz1.onrender.com
- **GitHub Repository:** https://github.com/ishika-bains/PulseWatch

---

## Table of Contents

1. [Problem Statement & Motivation](#problem-statement--motivation)
2. [Key Features](#key-features)
3. [Technology Stack](#technology-stack)
4. [System Architecture & Workflow](#system-architecture--workflow)
5. [How Website Monitoring Works](#how-website-monitoring-works)
6. [Monitor Statuses (`UP`, `DOWN`, `UNKNOWN`)](#monitor-statuses-up-down-unknown)
7. [Incident Detection & Resolution](#incident-detection--resolution)
8. [Dashboard Analytics & Metrics](#dashboard-analytics--metrics)
9. [Screenshots](#screenshots)
10. [Project Folder Structure](#project-folder-structure)
11. [Prerequisites & Local Setup](#prerequisites--local-setup)
12. [Environment Variables & Database Configuration](#environment-variables--database-configuration)
13. [REST API Reference](#rest-api-reference)
14. [Testing & Verified Results](#testing--verified-results)
15. [Docker Setup](#docker-setup)
16. [Render Deployment](#render-deployment)

---

## Problem Statement & Motivation

Modern web applications rely on multiple REST APIs, microservices, and third-party integrations. When an endpoint degrades or becomes unreachable, silent failures or latency spikes can impact users before engineering teams notice. Commercial observability platforms can be heavy or expensive for smaller teams and academic projects.

PulseWatch was built to provide a clean, self-hosted monitoring platform that demonstrates real-world backend concurrency, fault-tolerant HTTP health checking, transaction-safe persistence, and interactive analytics visualization.

---

## Key Features

- **Endpoint Monitor Management:** Create, list, filter, edit, pause/resume, and delete HTTP/HTTPS monitors with URL validation (`@ValidHttpUrl`) and duplicate-URL detection (`409 Conflict`).
- **Concurrent Automated Monitoring:** Spring Scheduling polls due endpoints and dispatches HTTP checks across a bounded `ExecutorService` thread pool without overlapping checks on the same endpoint.
- **On-Demand Health Checks:** Trigger an immediate live check for any monitor via `POST /api/monitors/{id}/check`.
- **Configurable Resilience Rules:** Set per-monitor check interval (`5–86400s`), request timeout (`1–60s`), and consecutive failure threshold (`1–20`).
- **Automated Incident Lifecycle:** Automatically opens an `OPEN` incident when a monitor reaches its failure threshold, avoids duplicate incidents on consecutive failures, and marks it `RESOLVED` with computed downtime duration on recovery.
- **Interactive SaaS Dashboard:** Light-themed responsive UI with overview KPIs, Chart.js latency/uptime/incident charts, filterable monitor and incident tables, form validation, delete confirmation modals, and toast feedback.
- **Multi-Environment Readiness:** Separate `dev` (in-memory H2) and `prod` (PostgreSQL) Spring profiles, multi-stage `Dockerfile`, `docker-compose.yml`, and `render.yaml` Blueprint.

---

## Technology Stack

| Layer | Technologies |
| --- | --- |
| **Language & Runtime** | Java JDK 27 |
| **Backend Framework** | Spring Boot 4.2.0 (Spring Web MVC, Spring Data JPA, Jakarta Bean Validation, Spring Boot Actuator) |
| **HTTP & Concurrency** | `java.net.http.HttpClient`, `ExecutorService`, `CompletableFuture`, `ConcurrentHashMap`, Spring `@Scheduled` |
| **Persistence & Databases** | Hibernate ORM, H2 Database (`dev` / tests), PostgreSQL (`prod`) |
| **Frontend** | HTML5, CSS3, Vanilla ES6 JavaScript, Chart.js 4 |
| **Testing** | JUnit 5, Mockito, Spring Boot Test, MockMvc |
| **Build & Containerization** | Apache Maven / Maven Wrapper (`mvnw`), Docker (multi-stage build), Docker Compose, Render Blueprint |

---

## System Architecture & Workflow

PulseWatch separates HTTP health-check I/O from database transactions and REST request handling using a clean layered architecture:

```mermaid
flowchart LR
    UI["Frontend Dashboard\n(HTML5 / CSS3 / JS + Chart.js)"] -->|REST JSON| CTRL["REST Controllers\n(Monitor, Incident, SystemStatus)"]
    CTRL --> SVC["Business Services\n(MonitorService, IncidentService, SystemStatusService)"]
    CTRL -->|Trigger Check| ENG["MonitoringEngineService\n(ExecutorService + In-Flight Guard)"]
    SCH["MonitoringScheduler\n(@Scheduled Polling)"] -->|Periodic Tick| ENG
    ENG -->|HTTP GET| HTTP["HttpHealthChecker\n(java.net.http.HttpClient)"]
    ENG -->|HealthCheckOutcome| PERSIST["MonitorCheckPersistenceService\n(@Transactional)"]
    PERSIST -->|Open / Resolve| INC["IncidentService"]
    SVC --> REPO["Spring Data JPA Repositories\n(MonitoredEndpoint, MonitoringResult, Incident)"]
    PERSIST --> REPO
    INC --> REPO
    REPO --> DB[("H2 Database (dev/test)\nPostgreSQL (prod)")]
```

### End-to-End Request & Monitoring Flow

1. A user registers an endpoint via the dashboard or `POST /api/monitors`. It starts in `UNKNOWN` state.
2. `MonitoringScheduler` runs on a configurable delay (`5000ms` default) and invokes `MonitoringEngineService.runScheduledChecks()`.
3. `MonitoringEngineService` selects enabled monitors whose `checkIntervalSeconds` has elapsed and adds each ID to an in-memory `inFlightMonitorIds` set (`ConcurrentHashMap.newKeySet()`) to prevent overlapping checks.
4. Worker threads in `monitoringExecutorService` invoke `HttpHealthChecker.check(url, timeoutSeconds)` **outside** any database transaction so slow HTTP responses never hold DB connections open.
5. `MonitorCheckPersistenceService.recordOutcome(...)` runs inside a short `@Transactional` boundary to update the endpoint's status, record a `MonitoringResult` row, and open or resolve an `Incident` when state transitions occur.
6. The frontend dashboard fetches live JSON from `/api/status`, `/api/monitors`, `/api/monitors/{id}/history`, `/api/monitors/{id}/stats`, and `/api/incidents` to render KPIs, tables, and Chart.js graphs.

---

## How Website Monitoring Works

- **HTTP Client Execution:** `HttpHealthChecker` uses `java.net.http.HttpClient` with redirect following (`HttpClient.Redirect.NORMAL`) and per-request timeouts (`Duration.ofSeconds(timeoutSeconds)`).
- **Latency Measurement:** Elapsed duration is measured in nanoseconds (`System.nanoTime()`) and stored in milliseconds (`responseTimeMs`).
- **Response Classification:**
  - HTTP `200–399` → Check **succeeds** (`success = true`).
  - HTTP `400+` → Check **fails** (`success = false`, `errorMessage = "HTTP status <code>"`).
  - `HttpTimeoutException` → Check **fails** (`httpStatus = null`, timeout message recorded).
  - `IOException` / connection error → Check **fails** (`httpStatus = null`, exception summary recorded).
- **Overlap Prevention:** Both scheduled polling (`runScheduledChecks`) and manual triggers (`triggerImmediateCheck`) guard on `inFlightMonitorIds` so two checks never race for the same endpoint.

---

## Monitor Statuses (`UP`, `DOWN`, `UNKNOWN`)

| Status | Meaning | When It Occurs |
| --- | --- | --- |
| **`UNKNOWN`** | Initial / unverified state | Assigned when a monitor is newly created or its URL is updated, and before its first check succeeds or reaches `failureThreshold`. |
| **`UP`** | Endpoint is healthy | Assigned immediately on a `200–399` HTTP check. Also stays `UP` during transient failures while `consecutiveFailures < failureThreshold`. |
| **`DOWN`** | Endpoint has failed threshold checks | Assigned once `consecutiveFailures >= failureThreshold` across consecutive failed checks. |

---

## Incident Detection & Resolution

PulseWatch prevents noisy alerts from single transient failures by tying incidents to the monitor's `failureThreshold`:

1. **Incident Creation (`OPEN`):** When a check fails and `consecutiveFailures >= failureThreshold`, `MonitorCheckPersistenceService` transitions the monitor to `DOWN` and calls `IncidentService.openIncidentIfAbsent(...)`.
2. **Duplicate Prevention:** If an `OPEN` incident already exists for that endpoint, subsequent consecutive failures do **not** create duplicate incidents.
3. **Incident Resolution (`RESOLVED`):** When a `DOWN` endpoint returns a successful `200–399` response, `consecutiveFailures` resets to `0`, the monitor transitions back to `UP`, and `IncidentService.resolveOpenIncident(...)` sets `status = RESOLVED`, records `resolvedAt`, and stores `durationSeconds = resolvedAt - startedAt`.
4. **Live Ongoing Duration:** For `OPEN` incidents, the API dynamically computes elapsed downtime from `startedAt` to the current UTC `Clock` instant.

---

## Dashboard Analytics & Metrics

- **Overview View:** Displays Total Monitors, Endpoints `UP`, Endpoints `DOWN`, `UNKNOWN` count, Overall Uptime %, Average Response Time (ms), Open Incidents count, multi-monitor response-time trends, overall success vs. failure breakdown, recent incident downtime bars, and an endpoints snapshot.
- **Monitors View:** Searchable, filterable table with Add/Edit validation modal, Pause/Resume toggle, Check Now trigger, and Delete confirmation modal.
- **Monitor Details View:** Per-endpoint uptime percentage, min/avg/max latency, latest HTTP status code, Chart.js response-time history line chart, success/failure doughnut chart, availability timeline bar chart, endpoint incidents, and full check execution log.
- **Incidents View:** Open vs. Resolved counters, cumulative downtime duration, status filter tabs (`All`, `Open`, `Resolved`), affected monitor links, start/recovery timestamps, and failure reasons.

---

## Screenshots

> Capture these 5 screenshots from the running dashboard and save them under `docs/screenshots/` using the exact filenames below:

### 1. Dashboard Overview
![PulseWatch Dashboard Overview](docs/screenshots/dashboard-overview.png)

### 2. Add Monitor & Monitored Endpoints
![PulseWatch Monitors Management](docs/screenshots/monitors-management.png)

### 3. Monitor Details & History
![PulseWatch Monitor Details and History](docs/screenshots/monitor-details-history.png)

### 4. Incident Management
![PulseWatch Incident Management](docs/screenshots/incident-management.png)

### 5. Analytics & Charts
![PulseWatch Analytics and Charts](docs/screenshots/analytics-charts.png)

---

## Project Folder Structure

```text
PulseWatch_project/
├── .dockerignore
├── .env.example
├── .gitignore
├── Dockerfile
├── docker-compose.yml
├── mvnw / mvnw.cmd
├── pom.xml
├── README.md
├── render.yaml
├── docs/
│   └── screenshots/                # Dashboard screenshots referenced by README
└── src/
    ├── main/
    │   ├── java/com/pulsewatch/
    │   │   ├── PulsewatchApplication.java
    │   │   ├── config/             # ClockConfig, MonitoringConfig, MonitoringProperties, SchedulingConfig
    │   │   ├── controller/         # MonitorController, IncidentController, SystemStatusController
    │   │   ├── dto/                # Java record request/response DTOs
    │   │   ├── entity/             # MonitoredEndpoint, MonitoringResult, Incident, MonitorStatus, IncidentStatus
    │   │   ├── exception/          # GlobalExceptionHandler, ResourceNotFoundException, DuplicateResourceException
    │   │   ├── repository/         # MonitoredEndpointRepository, MonitoringResultRepository, IncidentRepository
    │   │   ├── scheduler/          # MonitoringScheduler
    │   │   ├── service/            # MonitorService, MonitoringEngineService, HttpHealthChecker,
    │   │   │                       # MonitorCheckPersistenceService, IncidentService, SystemStatusService, MonitorMapper
    │   │   └── validation/         # @ValidHttpUrl, HttpUrlValidator
    │   └── resources/
    │       ├── application.properties
    │       ├── application-dev.properties
    │       ├── application-prod.properties
    │       └── static/
    │           ├── index.html
    │           ├── css/styles.css
    │           └── js/             # api.js, charts.js, app.js
    └── test/
        └── java/com/pulsewatch/
            ├── MonitorIntegrationTest.java
            ├── ProductionConfigResolutionTest.java
            ├── PulsewatchApplicationTests.java
            ├── controller/         # IncidentControllerTest, MonitorControllerTest, SystemStatusControllerTest
            └── service/            # HttpHealthCheckerTest, IncidentServiceTest, MonitorCheckPersistenceServiceTest,
                                    # MonitoringEngineServiceTest, MonitorServiceTest, SystemStatusServiceTest
```

---

## Prerequisites & Local Setup

### Prerequisites
- **Java JDK 27** (`JAVA_HOME` configured to JDK 27)
- **Maven Wrapper** (included in the repository: `mvnw.cmd` on Windows, `./mvnw` on macOS/Linux)
- **Docker & Docker Compose** *(optional, for containerized PostgreSQL execution)*

### Run Locally (`dev` Profile with H2)

```powershell
git clone https://github.com/ishika-bains/PulseWatch.git
cd PulseWatch
$env:JAVA_HOME = "C:\Program Files\Java\jdk-27.0.1.1"
.\mvnw.cmd spring-boot:run
```

On macOS/Linux:
```bash
./mvnw spring-boot:run
```

Access locally:
- **Dashboard:** `http://localhost:8080`
- **H2 Console:** `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:pulsewatchdb`, Username: `sa`, Password: empty)
- **Actuator Health:** `http://localhost:8080/actuator/health`

---

## Environment Variables & Database Configuration

PulseWatch uses Spring profiles (`SPRING_PROFILES_ACTIVE`, defaulting to `dev`) to keep local development zero-config while externalizing all production credentials via environment variables.

| Variable | Default (`dev` / Base) | Description |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `dev` | Active Spring profile (`dev` for H2, `prod` for PostgreSQL) |
| `PORT` | `8080` | HTTP server port (injected automatically by Render) |
| `DB_URL` | `jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${DB_NAME:pulsewatch}` | Full JDBC URL in `prod` profile |
| `DB_HOST` | `localhost` | PostgreSQL host (used when `DB_URL` is unset, e.g. Render) |
| `DB_PORT` | `5432` | PostgreSQL port |
| `DB_NAME` | `pulsewatch` | PostgreSQL database name |
| `DB_USERNAME` | `sa` (`dev`) / required (`prod`) | Database username |
| `DB_PASSWORD` | empty (`dev`) / required (`prod`) | Database password |
| `DB_POOL_SIZE` | `5` (`prod`) | Maximum HikariCP pool size in `prod` |
| `DB_POOL_MIN_IDLE` | `1` (`prod`) | Minimum idle HikariCP connections in `prod` |
| `JPA_DDL_AUTO` | `update` | Hibernate schema management mode |
| `PULSEWATCH_POOL_SIZE` | `10` (`5` on Render) | Thread pool size for concurrent HTTP checks |
| `PULSEWATCH_SCHEDULER_INTERVAL_MS` | `5000` (`10000` on Render) | Delay in milliseconds between scheduler ticks |
| `PULSEWATCH_CONNECT_TIMEOUT_SECONDS` | `10` | `HttpClient` TCP connect timeout |
| `PULSEWATCH_SCHEDULER_ENABLED` | `true` | Enables or disables scheduled background polling |

### Database Schema Summary
- `monitored_endpoints`: Stores endpoint configuration, current `status` (`UP`/`DOWN`/`UNKNOWN`), `consecutive_failures`, latest check timestamp/latency/HTTP status/error, and timestamps.
- `monitoring_results`: Many-to-one with `monitored_endpoints` (`endpoint_id` FK), indexed on `(endpoint_id, checked_at)` and `(checked_at)`.
- `incidents`: Many-to-one with `monitored_endpoints` (`endpoint_id` FK), storing `status` (`OPEN`/`RESOLVED`), `started_at`, `resolved_at`, `duration_seconds`, and `failure_reason`, indexed on `(endpoint_id, status)`, `(status, started_at)`, and `(started_at)`.

---

## REST API Reference

### Monitor Management & Analytics (`/api/monitors`)

| Method | Endpoint | Description |
| --- | --- | --- |
| `POST` | `/api/monitors` | Register a new endpoint monitor (`201 Created`) |
| `GET` | `/api/monitors` | List monitors, optionally filtered by `?enabled=true\|false` (`200 OK`) |
| `GET` | `/api/monitors/{id}` | Retrieve details for a specific monitor (`200 OK`) |
| `PUT` | `/api/monitors/{id}` | Update monitor configuration (`200 OK`) |
| `PATCH` | `/api/monitors/{id}/enabled` | Enable or pause monitoring (`200 OK`) |
| `DELETE` | `/api/monitors/{id}` | Delete a monitor and cascade its results & incidents (`204 No Content`) |
| `POST` | `/api/monitors/{id}/check` | Execute an immediate on-demand health check (`200 OK`) |
| `GET` | `/api/monitors/{id}/history?limit=50` | Retrieve recent check results (`1–500`, newest first) (`200 OK`) |
| `GET` | `/api/monitors/{id}/stats` | Retrieve uptime % and min/avg/max latency metrics (`200 OK`) |

### Incident Management

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/incidents?status=OPEN&limit=100` | List all incidents, optionally filtered by `OPEN` or `RESOLVED` (`200 OK`) |
| `GET` | `/api/incidents/{id}` | Retrieve details for a single incident (`200 OK`) |
| `GET` | `/api/monitors/{monitorId}/incidents` | List incidents for a specific monitor (`200 OK`) |

### System Status & Health

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/status` | System health, monitor counts (`UP`/`DOWN`/`UNKNOWN`), open incidents, overall uptime %, and avg latency (`200 OK`) |
| `GET` | `/actuator/health` | Spring Boot Actuator health endpoint with liveness/readiness probes |
| `GET` | `/actuator/info` | Spring Boot Actuator application info endpoint |

---

## Testing & Verified Results

Run the full unit, controller slice, configuration, and H2 integration test suite:

```powershell
.\mvnw.cmd clean test
```

### Verified Test Suite Breakdown (**37 tests passed, 0 failures, 0 errors, 0 skipped**)

- `MonitorControllerTest` (6 tests): CRUD endpoints, URL/bounds validation (`400`), duplicate URL conflict (`409`), malformed JSON (`400`), type mismatch (`400`), and unsupported HTTP method (`405`).
- `IncidentControllerTest` (1 test): Incident listing, status filtering, monitor incidents, and `404` handling.
- `SystemStatusControllerTest` (1 test): Aggregated `/api/status` endpoint payload.
- `MonitorIntegrationTest` (1 test): End-to-end H2 + JPA + MockMvc lifecycle covering monitor creation, threshold transitions (`UP → DOWN → UP`), duplicate-incident prevention, incident resolution, history, stats, disable, and cascade delete.
- `ProductionConfigResolutionTest` (3 tests): `prod` profile JDBC URL resolution from Render component variables and `DB_URL`, plus `PORT` binding.
- `PulsewatchApplicationTests` (1 test): Full Spring context startup.
- `HttpHealthCheckerTest` (5 tests): `2xx` success, `5xx` failure, `HttpTimeoutException`, `IOException`, and `InterruptedException` handling.
- `IncidentServiceTest` (5 tests): Incident creation, duplicate prevention, recovery & duration calculation, live open-incident duration, and `404` handling.
- `MonitorCheckPersistenceServiceTest` (3 tests): Consecutive failure threshold transitions, incident trigger/resolve integration, and deleted-monitor safety.
- `MonitoringEngineServiceTest` (4 tests): Concurrent execution of due monitors, interval filtering, in-flight overlap prevention for both scheduled and manual checks, and missing-monitor handling.
- `MonitorServiceTest` (6 tests): Defaults, duplicate detection, URL-change state reset & incident resolution, stats computation, enable/disable toggle, and `404` handling.
- `SystemStatusServiceTest` (1 test): Overall monitor counts, open incidents, uptime %, and latency aggregation.

---

## Docker Setup

Run PulseWatch together with a persistent PostgreSQL 17 container using [docker-compose.yml](docker-compose.yml):

1. Copy the environment template and set a secure PostgreSQL password:
   ```powershell
   Copy-Item .env.example .env
   ```
2. Build and start the containers:
   ```powershell
   docker compose up --build -d
   ```
3. Open `http://localhost:8080` (and verify health at `http://localhost:8080/actuator/health`).
4. Stop containers while keeping the `pulsewatch_pg_data` volume:
   ```powershell
   docker compose down
   ```

---

## Render Deployment

PulseWatch includes [render.yaml](render.yaml) (Render Blueprint) defining:
- A managed PostgreSQL instance (`pulsewatch-db`, database `pulsewatch`).
- A Docker web service (`pulsewatch`) built from [Dockerfile](Dockerfile) (`eclipse-temurin:27-jdk` → `eclipse-temurin:27-jre-alpine`) with container-aware JVM memory limits (`-XX:MaxRAMPercentage=70.0`), `SPRING_PROFILES_ACTIVE=prod`, `/actuator/health` health checks, and automatic `PORT` binding.

To deploy via Render:
1. Push the repository to GitHub (`https://github.com/ishika-bains/PulseWatch`).
2. Open the Render Dashboard → **New → Blueprint**, select the repository, and apply `render.yaml`.
3. Render provisions `pulsewatch-db`, injects `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, and `DB_PASSWORD` into `pulsewatch`, and serves the live application over HTTPS.
