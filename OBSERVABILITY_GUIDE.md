# Observability & Alerting Usage Guide

This guide explains how to start, view, search, and test **Distributed Tracing**, **Centralized Logging**, **Metrics**, and **`ServiceDown` Alerting** across the Employee Management microservices.

---

## 1. Quick Reference: UIs & Ports

| Tool | Purpose | URL | Credentials |
| :--- | :--- | :--- | :--- |
| **Grafana** | Centralized logs, metrics dashboards & alert rules | `http://localhost:3000` | Auto-logged in (or `admin` / `admin`) |
| **Prometheus** | Metrics scraper & PromQL explorer | `http://localhost:9090` | None |
| **Mailpit** | Local email inbox receiving `ServiceDown` alerts | `http://localhost:8025` | None |
| **Jaeger** | Distributed tracing waterfall UI | `http://localhost:16686` | None |
| **Loki** | Log aggregation HTTP API | `http://localhost:3100` | None |
| **Eureka (`discovery-server`)** | Service registry UI | `http://localhost:8761` | None |

---

## 2. Starting the Observability Stack & Services

### A. Start Docker Infrastructure
Run all infrastructure containers (Kafka, Keycloak, Jaeger, Loki, Promtail, Prometheus, Mailpit, Grafana):

```powershell
docker compose up -d kafka keycloak jaeger loki promtail prometheus mailpit grafana
```

*(Note: If an older standalone `ems-jaeger` container already exists and conflicts with `docker compose`, start the logging/monitoring services with `docker compose up -d loki promtail prometheus mailpit grafana` or remove the old `ems-jaeger` container once and re-run `docker compose up -d jaeger`.)*

### B. Start the Kept Java Microservices (IntelliJ or Terminal)
Run these 5 services in order (with MySQL running on port `3306`):
1. `discovery-server` (`:8761`)
2. `employee-service` (`:8082`)
3. `leave-service` (`:8084`)
4. `notification-service` (`:8086`)
5. `api-gateway` (`:8080`)

Verify all 5 services expose Prometheus metrics (`200 OK`) and Prometheus marks them **`UP`**:
* Open **`http://localhost:9090/targets`** -> under `ems-microservices`, all 5 endpoints (`host.docker.internal:8761`, `8080`, `8082`, `8084`, `8086`) should have State **`UP`**.

---

## 3. Using Centralized Logging (Grafana + Loki + Promtail)

Every microservice keeps human-readable logs in the IntelliJ console while writing single-line `logstash` JSON logs to **`logs/<service>.log`** (`logging.structured.format.file: logstash`). Promtail tails `./logs/*.log` (host/IntelliJ runs) and Docker `ems-*` containers and pushes them to Loki.

### View Logs in the Pre-Built Dashboard
1. Open **`http://localhost:3000`**.
2. Go to **Dashboards** -> **Employee Management** -> **EMS Centralized Logs**.
3. Use the dropdown filters at the top:
   * **`service`**: filter to one or more services (e.g., `api-gateway`, `leave-service`).
   * **`level`**: filter by `INFO`, `WARN`, `ERROR`, etc.
   * **`Search`**: paste any **`X-Correlation-Id`**, **`traceId`**, or keyword (e.g., `UnknownHostException`).

### Useful LogQL Queries (**Explore** -> select **`Loki`**)
* All logs for a single Postman/API request across services:
  ```logql
  {job="ems-logs"} | json | X_Correlation_Id="<paste-correlation-id>"
  ```
* All warnings and errors across all services:
  ```logql
  {job="ems-logs", level=~"ERROR|WARN"}
  ```
* Filter a specific service and format JSON fields:
  ```logql
  {job="ems-logs", service_name="leave-service"} | json | level="ERROR"
  ```

### Jump Straight from a Log Line to Its Distributed Trace
1. In Grafana **Explore** (`Loki`), expand any JSON log row that contains a `traceId`.
2. Click either:
   * **`Open in Jaeger UI`** -> opens `http://localhost:16686/trace/<traceId>` in a new tab.
   * **`Trace (Grafana)`** -> opens the trace inside Grafana split view (requires Jaeger reachable on the same Docker network as `http://jaeger:16686`).

---

## 4. Using Distributed Tracing & `X-Correlation-Id` (Jaeger + Postman)

1. In Postman, optionally add a request header when calling `http://localhost:8080/api/...`:
   * **Key:** `X-Correlation-Id`
   * **Value:** e.g., `demo-trace-01` *(if omitted, `api-gateway` generates a UUID automatically)*.
2. After sending the request, inspect Postman's **Response Headers** tab:
   * **`X-Correlation-Id`**: propagated across `api-gateway` -> Feign calls -> virtual-thread executors -> Kafka listeners.
   * **`X-Trace-Id`**: OpenTelemetry trace ID.
   * *(Error JSON bodies from domain services also return `"traceId"` and `"correlationId"`.)*
3. Open **`http://localhost:16686`** (Jaeger UI), paste **`X-Trace-Id`** into the **Lookup by Trace ID** search box (top-left or top-right), and click **Find Traces** to inspect every span and latency breakdown.

---

## 5. Using Metrics (Prometheus + Grafana)

### View the Pre-Built Health Dashboard
Open **`http://localhost:3000`** -> **Dashboards** -> **Employee Management** -> **EMS Service Health & Alerts** to see:
* **Service Availability (`UP` / `DOWN`)** status tiles for all 5 kept services
* **ServiceDown Alert Status** live panel
* **HTTP Request Rate (`req/s`)** per service
* **JVM Heap Memory Used** per service

### Useful PromQL Queries (**`http://localhost:9090/graph`** or Grafana **Explore** -> **`Prometheus`**)
* Check if every service is up (`1` = UP, `0` = DOWN):
  ```promql
  up{job="ems-microservices"}
  ```
* HTTP request rate per service:
  ```promql
  sum by (application) (rate(http_server_requests_seconds_count[1m]))
  ```
* HTTP `5xx` error rate per service:
  ```promql
  sum by (application) (rate(http_server_requests_seconds_count{status=~"5.."}[5m]))
  ```
* `p95` HTTP latency (seconds) per service:
  ```promql
  histogram_quantile(0.95, sum by (application, le) (rate(http_server_requests_seconds_bucket[5m])))
  ```
* JVM heap memory used per service:
  ```promql
  sum by (application) (jvm_memory_used_bytes{area="heap"})
  ```

---

## 6. Using & Testing `ServiceDown` Alerting (Grafana + Mailpit)

### How the Alert Works
* **Scrape Interval:** Prometheus scrapes `/actuator/prometheus` every **`10s`**.
* **Rule ([service-down-rules.yml](file:///C:/Users/TrueID/Downloads/Employee-Management/Employee-Management-master-1/Employee-Management-master/docker/logging/grafana/provisioning/alerting/service-down-rules.yml)):** Evaluates `up{job="ems-microservices"} < 1` every **`10s`**.
* **Trigger Window:** Enters **`Pending`** immediately when a service stops responding, transitions to **`Firing`** after **`30s`**, and sends an email (`group_wait: 10s`, `repeat_interval: 5m`) to `oncall@ems.local` via Mailpit (`mailpit:1025`).
* **Auto-Recovery:** Once the service restarts and `/actuator/prometheus` returns `200`, the alert transitions back to **`Normal`** and sends a **`[RESOLVED]`** email to Mailpit.

### Step-by-Step Test Drill (Try It Live)
1. Ensure all 5 services are running (`http://localhost:9090/targets` shows all 5 **`UP`**) and open **`http://localhost:3000/alerting/list`** (`ServiceDown` shows **`Normal`**).
2. **Stop one service** (for example, stop `leave-service` on port `8084` in IntelliJ).
3. Wait **~10–20 seconds**: refresh `http://localhost:3000/alerting/list` -> `ServiceDown` for `leave-service` enters **`Pending`**.
4. Wait **~30–45 seconds** total:
   * Grafana Alerting shows **`Firing`** (`Service leave-service (host.docker.internal:8084) is DOWN`).
   * Open **`http://localhost:8025`** (Mailpit) -> inspect the **`[FIRING:1] ServiceDown`** email sent to `oncall@ems.local`.
5. **Restart `leave-service`** in IntelliJ -> within ~20–40 seconds, Grafana shows **`Normal`** again and Mailpit receives the **`[RESOLVED]`** email.

---

## 7. Quick Troubleshooting

* **Prometheus shows `401 Unauthorized` or `404 Not Found` on `/actuator/prometheus`:**
  * Run **Reload All Maven Projects** in IntelliJ and restart that service so it loads `micrometer-registry-prometheus` and the updated `SecurityConfig` permitting `/actuator/prometheus`.
* **Logs show plain text instead of JSON, or aren't updating in Loki:**
  * Restart the service so it loads `logging.structured.format.file: logstash`, and verify `docker ps` shows `ems-promtail` and `ems-loki` running.
* **Want to turn structured JSON file logs back off temporarily?**
  * Launch the service with environment variable `LOG_STRUCTURED_FORMAT=none` (or remove `logging.structured.format.file`).
