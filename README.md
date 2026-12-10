# PulseWatch – Network & Application Experience Monitor

PulseWatch is a full-stack website and REST API availability monitoring platform built with **Java 27**, **Spring Boot 4.2.0**, **Spring Data JPA**, **PostgreSQL / H2**, and an interactive **HTML5 / CSS3 / JavaScript + Chart.js** SaaS dashboard.

It enables teams and developers to register HTTP/HTTPS endpoints, run concurrent periodic health checks, measure latency, track consecutive failures against configurable thresholds, automatically open and resolve downtime incidents, and inspect historical reliability analytics in real time.

---

## Problem Statement

Modern web applications depend on multiple microservices, REST APIs, and third-party endpoints. Without automated monitoring, silent outages, latency spikes, and intermittent HTTP `5xx` errors often go unnoticed until end users report failures. Existing commercial SaaS monitors can be costly or opaque for academic and self-hosted setups.

## Project Objectives

- Automate periodic HTTP availability and latency checks using Java's built-in `HttpClient` and a controlled `ExecutorService` thread pool.
- Prevent overlapping health checks on slow endpoints while respecting per-monitor intervals and timeouts.
- Eliminate alert noise by enforcing configurable consecutive failure thresholds before marking an endpoint `DOWN`.
- Automatically manage downtime incident lifecycles (`OPEN` → `RESOLVED`) with accurate start, recovery, and duration metrics.
- Persist monitoring history and incidents cleanly using Spring Data JPA across H2 (development/testing) and PostgreSQL (production).
- Deliver a responsive, SaaS-grade monitoring dashboard backed by real REST APIs and Chart.js visualizations.

---

## Key Features

- **Monitor Management:** Create, list, filter, edit, pause/resume, and delete HTTP/HTTPS endpoint monitors with URL validation, duplicate URL checks, and custom interval/timeout/threshold settings.
- **Concurrent Monitoring Engine:** Spring Scheduling dispatches due checks into a bounded `ExecutorService` thread pool, tracking in-flight monitor IDs via a `ConcurrentHashMap` set to prevent overlapping checks.
- **On-Demand & Automated Health Checks:** Supports scheduled background polling as well as instant manual checks via `POST /api/monitors/{id}/check`.
- **Incident Lifecycle Tracking:** Automatically opens an `OPEN` incident when a monitor reaches its failure threshold (avoiding duplicate incidents across consecutive failures) and marks it `RESOLVED` with computed downtime duration upon recovery to `UP`.
- **Interactive Analytics Dashboard:** Overview KPIs, response-time line charts, success vs. failure doughnut charts, uptime history bars, incident timelines, filterable tables, validation feedback, and toast notifications.
- **Environment-Ready Deployment:** Separate `dev` (H2) and `prod` (PostgreSQL) Spring profiles, multi-stage `Dockerfile`, and `docker-compose.yml` with health checks and persistent storage.

---

## Architecture Overview

PulseWatch follows a clean layered architecture separating web transport, business rules, concurrency, and persistence:

```mermaid
flowchart LR
    UI["Web Dashboard (HTML/CSS/JS + Chart.js)"] -->|REST JSON| CTRL["REST Controllers\n(Monitor, Incident, SystemStatus)"]
    CTRL --> SVC["Services\n(MonitorService, IncidentService, SystemStatusService)"]
    CTRL -->|Manual Check| ENG["MonitoringEngineService\n(ExecutorService + In-Flight Guard)"]
    SCH["MonitoringScheduler\n(@Scheduled)"] -->|Periodic Tick| ENG
    ENG -->|HTTP GET| HTTP["HttpHealthChecker\n(java.net.http.HttpClient)"]
    ENG -->|Outcome| PERSIST["MonitorCheckPersistenceService\n(@Transactional)"]
    PERSIST --> INC["IncidentService\n(OPEN / RESOLVED)"]
    SVC --> REPO["Spring Data JPA Repositories"]
    PERSIST --> REPO
    INC --> REPO
    REPO --> DB[("H2 (dev/test)\nPostgreSQL (prod)")]
```

---

## Technology Stack

| Layer | Technology |
| --- | --- |
| **Language & Runtime** | Java JDK 27 |
| **Backend Framework** | Spring Boot 4.2.0 (Spring Web MVC, Spring Data JPA, Validation, Actuator) |
| **HTTP & Concurrency** | `java.net.http.HttpClient`, `ExecutorService`, Spring Scheduling |
| **ORM & Databases** | Hibernate, H2 Database (`dev` / tests), PostgreSQL (`prod`) |
| **Frontend** | HTML5, CSS3, Vanilla ES6 JavaScript, Chart.js 4 |
| **Testing** | JUnit 5, Mockito, Spring Boot Test, MockMvc |
| **Containerization** | Docker (multi-stage build), Docker Compose |

---

## Project Folder Structure

```text
PulseWatch_project/
├── .env.example
├── .gitignore
├── .dockerignore
├── Dockerfile
├── docker-compose.yml
├── mvnw / mvnw.cmd
├── pom.xml
├── README.md
├── render.yaml
└── src/
    ├── main/
    │   ├── java/com/pulsewatch/
    │   │   ├── PulsewatchApplication.java
    │   │   ├── config/          # Clock, MonitoringProperties, HttpClient, ExecutorService, Scheduling
    │   │   ├── controller/      # MonitorController, IncidentController, SystemStatusController
    │   │   ├── dto/             # Request/Response Java records
    │   │   ├── entity/          # MonitoredEndpoint, MonitoringResult, Incident, enums
    │   │   ├── exception/       # GlobalExceptionHandler, ResourceNotFoundException, DuplicateResourceException
    │   │   ├── repository/      # Spring Data JPA repositories
    │   │   ├── scheduler/       # MonitoringScheduler
    │   │   ├── service/         # MonitorService, MonitoringEngineService, HttpHealthChecker, IncidentService, etc.
    │   │   └── validation/      # @ValidHttpUrl & HttpUrlValidator
    │   └── resources/
    │       ├── application.properties
    │       ├── application-dev.properties
    │       ├── application-prod.properties
    │       └── static/
    │           ├── index.html
    │           ├── css/styles.css
    │           └── js/          # api.js, charts.js, app.js
    └── test/
        └── java/com/pulsewatch/ # Unit, WebMvc slice, and full integration tests
```

---

## Database Design

### 1. `monitored_endpoints`
- `id` (PK), `name`, `url`
- `check_interval_seconds`, `timeout_seconds`, `failure_threshold`, `enabled`
- `status` (`UP`, `DOWN`, `UNKNOWN`), `consecutive_failures`
- `last_checked_at`, `last_response_time_ms`, `last_http_status`, `last_error`
- `created_at`, `updated_at`

### 2. `monitoring_results` (`@ManyToOne` → `monitored_endpoints.id`)
- `id` (PK), `endpoint_id` (FK)
- `checked_at`, `success`, `http_status`, `response_time_ms`, `error_message`
- Indexes: `(endpoint_id, checked_at)` and `(checked_at)`

### 3. `incidents` (`@ManyToOne` → `monitored_endpoints.id`)
- `id` (PK), `endpoint_id` (FK)
- `status` (`OPEN`, `RESOLVED`), `started_at`, `resolved_at`, `duration_seconds`, `failure_reason`
- Indexes: `(endpoint_id, status)`, `(status, started_at)`, and `(started_at)`

---

## REST API Documentation

### Monitor Endpoints (`/api/monitors`)

| Method | Endpoint | Description |
| --- | --- | --- |
| `POST` | `/api/monitors` | Register a new monitor (`201 Created`) |
| `GET` | `/api/monitors` | List monitors (optional `?enabled=true\|false`) |
| `GET` | `/api/monitors/{id}` | Get monitor details |
| `PUT` | `/api/monitors/{id}` | Update monitor configuration |
| `PATCH` | `/api/monitors/{id}/enabled` | Enable or pause monitoring |
| `DELETE` | `/api/monitors/{id}` | Delete monitor, results, and incidents (`204 No Content`) |
| `POST` | `/api/monitors/{id}/check` | Trigger an immediate health check |
| `GET` | `/api/monitors/{id}/history?limit=50` | Retrieve recent check results |
| `GET` | `/api/monitors/{id}/stats` | Retrieve uptime % and latency min/avg/max |

#### Example: Create Monitor
**Request (`POST /api/monitors`):**
```json
{
  "name": "Production Auth API",
  "url": "https://auth.example.com/health",
  "checkIntervalSeconds": 30,
  "timeoutSeconds": 5,
  "failureThreshold": 3,
  "enabled": true
}
```

**Response (`201 Created`):**
```json
{
  "id": 1,
  "name": "Production Auth API",
  "url": "https://auth.example.com/health",
  "checkIntervalSeconds": 30,
  "timeoutSeconds": 5,
  "failureThreshold": 3,
  "enabled": true,
  "status": "UNKNOWN",
  "consecutiveFailures": 0,
  "lastCheckedAt": null,
  "lastResponseTimeMs": null,
  "lastHttpStatus": null,
  "lastError": null,
  "createdAt": "2026-12-10T17:00:00Z",
  "updatedAt": "2026-12-10T17:00:00Z"
}
```

### Incident & System Endpoints

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/incidents?status=OPEN&limit=100` | List all incidents (optional `status`: `OPEN` / `RESOLVED`) |
| `GET` | `/api/incidents/{id}` | Get incident details |
| `GET` | `/api/monitors/{monitorId}/incidents` | List incidents for a specific monitor |
| `GET` | `/api/status` | System status, monitor summary counts, open incidents, uptime % |
| `GET` | `/actuator/health` | Spring Boot Actuator liveness/readiness health endpoint |

#### Example: Incident Response (`GET /api/incidents`)
```json
[
  {
    "id": 1,
    "monitorId": 2,
    "monitorName": "Payment Gateway",
    "monitorUrl": "https://payments.example.com/health",
    "status": "RESOLVED",
    "startedAt": "2026-12-10T17:05:00Z",
    "resolvedAt": "2026-12-10T17:07:30Z",
    "durationSeconds": 150,
    "failureReason": "Request timed out after 5s"
  }
]
```

---

## Local Setup & Running with Maven Wrapper

### Prerequisites
- **Java JDK 27** (`JAVA_HOME` pointing to JDK 27)
- **Maven Wrapper** (included: `mvnw.cmd` on Windows, `./mvnw` on Linux/macOS)

### Run in Development Mode (`dev` profile – H2)
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-27.0.1.1"
.\mvnw.cmd spring-boot:run
```

Open the dashboard at: `http://localhost:8080`  
H2 Console: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:pulsewatchdb`, User: `sa`, Password: empty)

### Run Automated Tests
```powershell
.\mvnw.cmd clean test
```

### Run in Production Mode (`prod` profile – PostgreSQL)
```powershell
$env:SPRING_PROFILES_ACTIVE = "prod"
$env:DB_URL = "jdbc:postgresql://localhost:5432/pulsewatch"
$env:DB_USERNAME = "pulsewatch_user"
$env:DB_PASSWORD = "your_secure_password"
.\mvnw.cmd spring-boot:run
```

---

## Running with Docker Compose

1. Create your local environment file from the template:
   ```powershell
   Copy-Item .env.example .env
   ```
2. Update `POSTGRES_PASSWORD` in `.env` with a strong password.
3. Build and start PostgreSQL and PulseWatch:
   ```powershell
   docker compose up --build -d
   ```
4. Verify service health and open the dashboard:
   - Dashboard: `http://localhost:8080`
   - Health Check: `http://localhost:8080/actuator/health`
5. Stop containers (while keeping the PostgreSQL data volume):
   ```powershell
   docker compose down
   ```

### 5. Cloud Deployment (Render Blueprint)

The repository includes [render.yaml](render.yaml) configured for Docker deployment with a managed PostgreSQL instance (`pulsewatch-db`), `SPRING_PROFILES_ACTIVE=prod`, container-aware JVM memory limits in `Dockerfile`, bounded HikariCP pooling, and `/actuator/health` health checks:

1. Commit and push the repository to GitHub.
2. In the Render dashboard, choose **New → Blueprint** and connect your GitHub repository.
3. Render automatically provisions the `pulsewatch-db` PostgreSQL database, assigns a dynamic `PORT` (bound by `server.port=${PORT:8080}`), and injects `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, and `DB_PASSWORD` into the `pulsewatch` web service.
4. Once the deploy finishes, Render routes public HTTPS traffic to `/actuator/health` and the PulseWatch dashboard.

---

## Screenshots

> Add captured screenshots from `http://localhost:8080` into a `docs/screenshots/` folder when publishing to GitHub:

- `docs/screenshots/overview-dashboard.png` — Overview KPIs, response-time chart, uptime doughnut, and recent incidents
- `docs/screenshots/monitors-management.png` — Monitor table, filters, and Add/Edit monitor modal
- `docs/screenshots/monitor-details.png` — Endpoint latency trend, availability timeline, and check execution logs
- `docs/screenshots/incidents-history.png` — Open/Resolved incident table with downtime durations

---

## Future Enhancements

- Email, Slack, or Discord webhook notifications when incidents open or resolve
- Multi-region probe workers for distributed latency comparison
- SSL/TLS certificate expiration monitoring and DNS resolution checks
- Role-based authentication (Spring Security + JWT) for multi-user workspaces
- Exportable SLA/uptime PDF & CSV reports
