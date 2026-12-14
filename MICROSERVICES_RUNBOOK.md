# Employee Management Microservices Runbook

## Service Architecture

| Service | Folder | Port | Database | Purpose |
| --- | --- | --- | --- | --- |
| Discovery Server | `discovery-server/` | `8761` | — | Netflix Eureka service registry |
| API Gateway | `api-gateway/` | `8080` | — | JWT verification, routing |
| Auth Service | `auth-service/` | `8081` | `auth_db` | Login, JWT minting, admin accounts, Kafka consumer (`employee.credential-sync`, `employee.deleted`) |
| Employee Service | `employee-service/` | `8082` | `employee_db` | Employees, departments, Kafka producer (`employee.created`, `employee.credential-sync`, `employee.deleted`) |
| Attendance Service | `attendance-service/` | `8083` | `attendance_db` | Check-in/out, manual attendance, holidays (Caffeine), absent scheduler, `leave.decision` Kafka consumer |
| Leave Service | `leave-service/` | `8084` | `leave_db` | Leave policies (Caffeine), balances, requests, `leave.decision` Kafka producer, `employee.deleted` consumer |
| Payroll Service | `payroll-service/` | `8085` | `payroll_db` | Salary structures, payroll generation, `payslip.generated` Kafka producer, `employee.deleted` consumer |
| Notification Service | `notification-service/` | `8086` | — | Kafka consumer for `employee.created`, `leave.decision`, `payslip.generated` |

## API Gateway Routes (`:8080`)

- `/api/auth/**` -> `lb://auth-service` (`StripPrefix=1`)
- `/api/admins/**` -> `lb://auth-service` (`StripPrefix=1`)
- `/api/employees/*/salary-structure` -> `lb://payroll-service` (`StripPrefix=1`)
- `/api/payroll/**` -> `lb://payroll-service` (`StripPrefix=1`)
- `/api/employees/**` -> `lb://employee-service` (`StripPrefix=1`)
- `/api/departments/**` -> `lb://employee-service` (`StripPrefix=1`)
- `/api/attendance/**` -> `lb://attendance-service` (`StripPrefix=1`)
- `/api/holidays/**` -> `lb://attendance-service` (`StripPrefix=1`)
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
2. Start MySQL, Kafka, Discovery Server, all domain services, Notification Service, and API Gateway:

```powershell
docker compose up --build
```

Default seeded admin credentials on a fresh `auth_db`:
- `username`: `admin`
- `password`: `admin12345` (override via `AUTH_DEFAULT_ADMIN_PASSWORD`)
