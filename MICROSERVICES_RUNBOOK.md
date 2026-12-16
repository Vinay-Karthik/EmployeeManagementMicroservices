# Employee Management Microservices Runbook

## Service Architecture

| Service | Folder | Port | Database | Purpose |
| --- | --- | --- | --- | --- |
| Keycloak | `docker/keycloak/` | `8180` | — | OAuth2 / OIDC Identity Provider (`employee-management` realm) |
| Discovery Server | `discovery-server/` | `8761` | — | Netflix Eureka service registry |
| API Gateway | `api-gateway/` | `8080` | — | Keycloak OAuth2 RS256 verification, routing |
| Employee Service | `employee-service/` | `8082` | `employee_db` | Employees & departments CRUD, Kafka producer (`employee.created`, `employee.deleted`) |
| Attendance Service | `attendance-service/` | `8083` | `attendance_service_db` | Check-in/out, attendance read APIs, internal holidays (Caffeine), absent scheduler, `leave.decision` Kafka consumer |
| Leave Service | `leave-service/` | `8084` | `leave_db` | Leave balances & requests (apply, list, approve/reject), `leave.decision` Kafka producer, `employee.deleted` consumer |
| Payroll Service | `payroll-service/` | `8085` | `payroll_db` | Salary structures, per-employee payroll generation & payslip lookup, `payslip.generated` Kafka producer, `employee.deleted` consumer |
| Notification Service | `notification-service/` | `8086` | — | Kafka consumer for `employee.created`, `leave.decision`, `payslip.generated` |

## API Gateway Routes (`:8080`)

- `/api/employees/*/salary-structure` -> `lb://payroll-service` (`StripPrefix=1`)
- `/api/payroll/**` -> `lb://payroll-service` (`StripPrefix=1`)
- `/api/employees/**` -> `lb://employee-service` (`StripPrefix=1`)
- `/api/departments/**` -> `lb://employee-service` (`StripPrefix=1`)
- `/api/attendance/**` -> `lb://attendance-service` (`StripPrefix=1`)
- `/api/leaves/**` -> `lb://leave-service` (`StripPrefix=1`)

## Build & Test All Services

Run tests and package executable JARs for all 7 services:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\build-and-test.ps1
```

Or run tests only:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\build-and-test.ps1 -SkipPackage
```

## Run Full Stack with Docker Compose

1. Build all service JARs first (`.\scripts\build-and-test.ps1`).
2. Start MySQL, Kafka, Keycloak (`8180`, realm `employee-management`), Discovery Server, all domain services, Notification Service, and API Gateway:

```powershell
docker compose up --build
```

Keycloak authentication endpoints:
- OIDC Discovery: `http://localhost:8180/realms/employee-management/.well-known/openid-configuration`
- Direct OIDC Token (`client_id=ems-api`): `http://localhost:8180/realms/employee-management/protocol/openid-connect/token`

Default seeded admin credentials in Keycloak realm:
- `username`: `admin`
- `password`: `admin12345`

## Distributed Tracing & Correlation IDs (Jaeger)

1. Start Jaeger (included in `docker-compose.yml`):

```powershell
docker compose up -d jaeger
```

- Jaeger UI: `http://localhost:16686`
- OTLP HTTP ingestion endpoint: `http://localhost:4318/v1/traces` (configured via `OTLP_TRACING_ENDPOINT`)

2. Correlation headers:
- Send an optional `X-Correlation-Id` header on any request to `http://localhost:8080/api/...` (if omitted, `api-gateway` generates a UUID).
- Responses return `X-Correlation-Id` and `X-Trace-Id`; error payloads from domain services also include `traceId` and `correlationId`.
- All logs in `logs/*.log` (except `discovery-server`) format entries as `[<service>,<traceId>,<spanId>,<correlationId>]`.
- Search a single trace across all service logs from PowerShell:

```powershell
Select-String -Path logs\*.log -Pattern "<traceId-or-correlationId>"
```

## Centralized Logging (Grafana + Loki + Promtail)

1. Start Loki (`:3100`), Promtail, and Grafana (`:3000`):

```powershell
docker compose up -d loki promtail grafana
```

- Grafana UI: `http://localhost:3000` (includes pre-provisioned **EMS Centralized Logs** dashboard, **Loki**, and **Jaeger** datasources)
- Loki API: `http://localhost:3100`
- Structured JSON logs: Services write `logstash` JSON records to `logs/<service>.log` (via `logging.structured.format.file: ${LOG_STRUCTURED_FORMAT:logstash}`) while keeping console logs human-readable. Promtail ships both `./logs/*.log` (IntelliJ/host runs) and Docker `ems-*` container logs to Loki.
- Example LogQL queries in Grafana Explore:
  - By correlation ID across all services: `{job="ems-logs"} | json | X_Correlation_Id="<correlationId>"`
  - Warnings & errors across all services: `{job="ems-logs", level=~"ERROR|WARN"}`
  - Click the **Open in Jaeger UI** / **Trace (Grafana)** derived field on any `traceId` to jump straight to that request's distributed trace.

## Metrics & `ServiceDown` Alerting (Prometheus + Grafana + Mailpit)

1. Start Prometheus (`:9090`), Mailpit (`:8025` / `:1025`), and Grafana (`:3000`):

```powershell
docker compose up -d prometheus mailpit grafana
```

- Prometheus UI & Targets: `http://localhost:9090/targets` (scrapes `/actuator/prometheus` on `host.docker.internal` ports `8761`, `8080`, `8082`, `8084`, `8086` every `10s`)
- Grafana Alert Rules: `http://localhost:3000/alerting/list` and **EMS Service Health & Alerts** dashboard
- Mailpit Alert Email Inbox: `http://localhost:8025` (`oncall@ems.local` receives `ServiceDown` firing and recovery emails via `mailpit:1025`)
- **Rule behavior:** `ServiceDown` triggers `Pending` when `up{job="ems-microservices"} < 1`, transitions to `Firing` after `30s`, and dispatches an email to Mailpit (followed by a resolved email when the service comes back `UP`).
