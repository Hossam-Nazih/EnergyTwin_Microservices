# EnergyTwin Smart - microservices

Energy consumption forecasting with live threshold alerts: Java 21 / Spring Boot 3.3 microservices, a Python AI service
(deep learning only: TFT (default), WaveNet, BiLSTM and BiGRU with attention, GRU, LSTM), a React dashboard, Docker Compose, and CI with Jenkins and SonarQube.
Implements the architecture of the Sprint 1-2 design document (EMSI, 2026).

## Services

| Part | Port | Role |
|---|---|---|
| `api-gateway` | 8080 | single entry point: JWT check, CORS, request id, rate limit |
| `discovery-server` | 8761 | Eureka registry |
| `config-server` | 8888 | central configuration from `config-repo/` |
| `auth-service` | 8084 | users, roles, tokens |
| `meter-service` | 8081 | CSV import, causal imputation, observations |
| `energy-forecast-service` | 8082 | forecasts, archive, model comparison |
| `threshold-service` | 8083 | thresholds, alerts, WebSocket |
| `ai-inference` (`inference_service/`, `models/`) | 8000 | serves the trained models |
| `frontend` | 3000 | React dashboard |

Events go through RabbitMQ; each service has its own PostgreSQL database. In Docker only the gateway, dashboard, Eureka
and the monitoring UIs are reachable from the host, because the services trust their network for `/internal` calls.

## Start (Windows)

Needs Docker Desktop (and Maven, or the script downloads it in a container).

`start.cmd` starts the application, SonarQube and Jenkins (`start.cmd app` or `start.cmd ci` for one part); `stop.cmd`
stops them. It creates `.env` with random passwords. Everything together needs a lot of memory: give Docker at least 8 GB.

On other systems: copy `.env.example` to `.env`, set values, `mvn -DskipTests package`, `docker compose up --build`.

## Develop without Docker

`mvn install`, then each service with H2 and no broker:
`mvn -pl auth-service spring-boot:run -Dspring-boot.run.profiles=dev` (same for the other services).
The AI service: in `inference_service/`, `pip install -r requirements.txt` then `python -m uvicorn app:app --port 8000`.
Sample requests: `requests.http`; data to import: `sample-data/sample_B_14d.csv`.
The models need at least one week of measurements (169 hourly values for building B, 1009 ten-minute values for A).

## CI

`Jenkinsfile` builds and tests the Java services, builds the dashboard, tests the AI service with the real models and
checks the Compose file, then runs the SonarQube analysis and quality gate. Setup: [`ci/`](ci/README.md).

## Behaviour worth knowing

* Events are not lost when RabbitMQ is down: services keep them pending in their database and retry every 15 s
  (at-least-once delivery, stable event ids).
* Login and register are limited to 30 requests per minute per client address.
* Only the owner of a threshold, or an ADMIN, can acknowledge its alerts. WebSocket clients can only subscribe.

## Differences from the design document

* Config Server reads a folder (`config-repo/`), not a separate Git repository. No secrets are stored there.
* forecast to ai-inference uses Spring `RestClient`, the design says `WebClient`.
* No automatic fallback to another model when another model fails (optional in the design).

## Threshold service, dashboard and monitoring

### `threshold-service` (port 8083)
* **Run in dev mode** (H2, no broker, no Eureka):
  `mvn -pl threshold-service spring-boot:run -Dspring-boot.run.profiles=dev`
* **REST endpoints** (authenticated with Bearer JWT; routed via gateway on `http://localhost:8080`):
  * `POST /api/thresholds` — create threshold (`409` on duplicate `(buildingId, name)`)
  * `GET /api/thresholds?buildingId=&active=` — list thresholds
  * `GET /api/thresholds/{id}` — get threshold (`404` if missing)
  * `PUT /api/thresholds/{id}` — update threshold (`403` if not creator, `409` on duplicate name)
  * `DELETE /api/thresholds/{id}` — delete threshold (`403` if not creator)
  * `GET /api/alerts?buildingId=&status=&page=0&size=50` — paginated alert history
  * `PATCH /api/alerts/{id}/ack` — acknowledge `OPEN` alert (owner of the threshold or ADMIN, else `403`; `409` if already acknowledged)
* **RabbitMQ events**:
  * Consumes `ForecastCreated` from `threshold.q.forecasts` (routing key `forecast.created`, DLQ `threshold.q.forecasts.dlq`).
  * Evaluates active thresholds for the building idempotently (`uq_alert_forecast_threshold`), saves `OPEN` alerts, and publishes `AlertRaised` to `energytwin.events` (`threshold.alert.raised`).
* **WebSocket (STOMP)**:
  * Endpoint `/ws/alerts` (gateway allows the HTTP upgrade through; JWT is validated on the STOMP `CONNECT` `Authorization: Bearer ...` header).
  * Pushes `AlertDto` payloads to `/topic/alerts` and `/topic/alerts/{buildingId}`.

### React Dashboard (`frontend/`, port 3000)
* Run locally: `cd frontend && npm install && npm run dev` (talks to `http://localhost:8080` or `VITE_API_BASE_URL`).
* Includes Login/Register (with JWT refresh), Building Overview + Forecast Chart (90% CI) + Live WebSocket Alerts, Threshold CRUD, Alerts History, Model Comparison & Accuracy, and CSV Import with job polling.

### Monitoring, Tracing & Tests
* **Endpoints**: every service exposes `/actuator/health`, `/actuator/info`, `/actuator/prometheus` and sends Brave traces to Zipkin (`ZIPKIN_URL`).
* **Docker Compose**: `docker compose up --build` starts Postgres, RabbitMQ, Zipkin (`9411`), Prometheus (`9090`), Grafana (`3001`, pre-provisioned `EnergyTwin Smart Overview` dashboard), all 7 Java services, and `frontend` (`3000`).
* **REST & Load tests**: `requests.http`, `tests/EnergyTwin.postman_collection.json`, `node tests/load-test.mjs` (or `k6 run tests/k6-load-test.js`), and `scripts/demo.ps1`.

## Security and known limits

Done:
* **Refresh token** is an `HttpOnly`, `SameSite=Strict` cookie (a script in the page cannot read it); the access token lives only in the browser's memory, nothing is kept in `localStorage`. Set `energytwin.cookie.secure=true` when the site runs on HTTPS.
* **Logout** (`POST /api/auth/logout`) cancels the refresh token on the server.
* **Live alerts** read a fresh token before every (re)connection, so the line reconnects by itself after 15 minutes.
* **Reading** limits and alerts is limited to their owner (an ADMIN sees all); live alerts follow the same rule (`/user/queue/alerts`; `/topic/alerts` is for admins).
* **Units**: a limit whose unit differs from the forecast's unit (kW against Wh) is ignored and logged, it never raises an alert.
* A building without a trained model gets a clear `422` ("needs its own training"), not a bare 404.

Not done (choices for this project, and what the next step would be):
* **Models are trained for houses A and B only.** A new building needs its own training: the next step is a training pipeline (the Kaggle notebook is the starting point).
* **No automatic retraining.** The real errors are already stored (Models page), so a retraining job could start when they grow.
* **The request counter of the gateway is in memory.** With several gateways, Redis would share it.
* **Config Server reads a folder (`config-repo/`), not Git.** Simpler here; Git would add the history of changes.
* **SonarQube**: the pipeline contains the analysis and quality-gate stage, but it has to be run on your machine (it needs the token, see `ci/README.md`).

## Team

Group G2, EMSI. The work is divided into three equal parts of three components each.

| Member | Components |
|---|---|
| Hossam Nazih | API gateway, Eureka and config server; `auth-service`; `meter-service` |
| Mouad Agdouz | `threshold-service`; React dashboard; monitoring (Prometheus, Grafana, Zipkin) |
| Zahira Bennaqt | `energy-forecast-service`; AI inference service and models; tests and CI (Jenkins, SonarQube) |
