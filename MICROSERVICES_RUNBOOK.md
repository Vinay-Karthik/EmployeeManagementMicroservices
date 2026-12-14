# Employee Management Microservices Runbook

## Service Architecture

| Service | Folder | Port | Database | Purpose |
| --- | --- | --- | --- | --- |
| Keycloak | `docker/keycloak/` | `8180` | — | OAuth2 / OIDC Identity Provider (`employee-management` realm) |
| Discovery Server | `discovery-server/` | `8761` | — | Netflix Eureka service registry |
| API Gateway | `api-gateway/` | `8080` | — | Keycloak OAuth2 RS256 verification, routing |
| Auth Service | `auth-service/` | `8081` | `auth_db` | Keycloak login proxy (`POST /auth/login`), Keycloak user sync, internal admin lookup & credentials API, Kafka consumer (`employee.credential-sync`, `employee.deleted`) |
| Employee Service | `employee-service/` | `8082` | `employee_db` | Employees & departments CRUD, Kafka producer (`employee.created`, `employee.credential-sync`, `employee.deleted`) |
| Attendance Service | `attendance-service/` | `8083` | `attendance_service_db` | Check-in/out, attendance read APIs, internal holidays (Caffeine), absent scheduler, `leave.decision` Kafka consumer |
| Leave Service | `leave-service/` | `8084` | `leave_db` | Leave balances & requests (apply, list, approve/reject), `leave.decision` Kafka producer, `employee.deleted` consumer |
| Payroll Service | `payroll-service/` | `8085` | `payroll_db` | Salary structures, per-employee payroll generation & payslip lookup, `payslip.generated` Kafka producer, `employee.deleted` consumer |
| Notification Service | `notification-service/` | `8086` | — | Kafka consumer for `employee.created`, `leave.decision`, `payslip.generated` |

## API Gateway Routes (`:8080`)

- `/api/auth/**` -> `lb://auth-service` (`StripPrefix=1`)
- `/api/employees/*/salary-structure` -> `lb://payroll-service` (`StripPrefix=1`)
- `/api/payroll/**` -> `lb://payroll-service` (`StripPrefix=1`)
- `/api/employees/**` -> `lb://employee-service` (`StripPrefix=1`)
- `/api/departments/**` -> `lb://employee-service` (`StripPrefix=1`)
- `/api/attendance/**` -> `lb://attendance-service` (`StripPrefix=1`)
- `/api/leaves/**` -> `lb://leave-service` (`StripPrefix=1`)

## Build & Test All Services

Run tests and package executable JARs for all 8 services:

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
- Gateway login proxy (`POST http://localhost:8080/api/auth/login`): delegates to Keycloak and returns `accessToken`.

Default seeded admin credentials on a fresh `auth_db` / Keycloak realm:
- `username`: `admin`
- `password`: `admin12345` (override via `AUTH_DEFAULT_ADMIN_PASSWORD`)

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
