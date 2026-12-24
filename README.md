<p align="center"><img src="assets/logo.svg" alt="EnergyTwin Smart logo" width="520"></p>

# EnergyTwin Smart

EnergyTwin Smart tries to guess how much energy a building is going to use next. You pick a limit, and when the guess
goes above it, you get an alert on the dashboard. We wrote the backend as Spring Boot microservices, put the models in
a small Python service and built the dashboard with React.

It's our project for 5IIR at EMSI (group G1).

## Table of contents

- [Software architecture](#software-architecture)
- [Docker configuration](#docker-configuration)
- [Features](#features)
- [Technical stack](#technical-stack)
- [Backend project structure](#backend-project-structure)
- [Getting started](#getting-started)
- [Screenshots](#screenshots)
- [Video demonstration](#video-demonstration)
- [Contributors](#contributors)
- [Contact](#contact)
- [Contributing](#contributing)
- [Acknowledgments](#acknowledgments)

## Software architecture

![EnergyTwin Architecture](assets/architecture.png)

The dashboard only ever talks to the API gateway, with normal REST calls and a WebSocket for the alerts. The gateway
sends each request to the right service. Eureka lets the services find each other, and the config server gives them
their settings. When one service has news for another, it goes through RabbitMQ. Each business service keeps its data
in its own PostgreSQL database.

## Docker configuration

We use Docker for everything, so you don't need to install PostgreSQL or RabbitMQ on your machine.

### Backend Docker configuration

This is the important part of `docker-compose.yml`:

```yaml
x-java: &java-env
  JAVA_TOOL_OPTIONS: -Xmx256m -XX:+UseSerialGC

services:
  postgres:
    image: postgres:16
    environment:
      POSTGRES_USER: ${DB_USER:-energytwin}
      POSTGRES_PASSWORD: ${DB_PASSWORD:?set DB_PASSWORD in .env}
    volumes:
      - pgdata:/var/lib/postgresql/data
      - ./docker/init-databases.sql:/docker-entrypoint-initdb.d/init.sql:ro
    ports: ["127.0.0.1:5432:5432"]
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${DB_USER:-energytwin}"]
      interval: 5s
      retries: 10

  rabbitmq:
    image: rabbitmq:3-management
    ports: ["127.0.0.1:5672:5672", "127.0.0.1:15672:15672"]
    healthcheck:
      # as the rabbitmq user: run as root during start-up, it would create an .erlang.cookie the broker cannot read
      test: ["CMD", "gosu", "rabbitmq", "rabbitmq-diagnostics", "-q", "ping"]
      interval: 10s
      retries: 30
      start_period: 20s

  api-gateway:
    build: {context: ., dockerfile: docker/Dockerfile, args: {JAR: api-gateway/target/api-gateway-1.0.0.jar}}
    environment:
      <<: *java-env
      CONFIG_URL: http://config-server:8888
      SPRING_PROFILES_ACTIVE: docker
      EUREKA_URL: http://discovery-server:8761/eureka
      JWT_SECRET: ${JWT_SECRET:?set JWT_SECRET in .env}
      ZIPKIN_URL: http://zipkin:9411/api/v2/spans
    ports: ["8080:8080"]
    depends_on:
      discovery-server: {condition: service_started}
      config-server: {condition: service_healthy}

  meter-service:
    build: {context: ., dockerfile: docker/Dockerfile, args: {JAR: meter-service/target/meter-service-1.0.0.jar}}
    environment:
      <<: *java-env
      CONFIG_URL: http://config-server:8888
      SPRING_PROFILES_ACTIVE: docker
      EUREKA_URL: http://discovery-server:8761/eureka
      DB_URL: jdbc:postgresql://postgres:5432/meter_db
      DB_USER: ${DB_USER:-energytwin}
      DB_PASSWORD: ${DB_PASSWORD}
      JWT_SECRET: ${JWT_SECRET}
      RABBIT_HOST: rabbitmq
      ZIPKIN_URL: http://zipkin:9411/api/v2/spans
    depends_on:
      config-server: {condition: service_healthy}
      postgres: {condition: service_healthy}
      rabbitmq: {condition: service_healthy}
      discovery-server: {condition: service_started}

  ai-inference:
    build: {context: ., dockerfile: inference_service/Dockerfile}
    healthcheck:
      test: ["CMD", "python", "-c", "import urllib.request; urllib.request.urlopen('http://localhost:8000/health')"]
      interval: 10s
      retries: 30

  frontend:
    build:
      context: ./frontend
      dockerfile: Dockerfile
      args:
        VITE_API_BASE_URL: ${VITE_API_BASE_URL:-http://localhost:8080}
    ports: ["3000:3000"]
    depends_on: [api-gateway]

  # ... the other services are in docker-compose.yml

volumes:
  pgdata:
```

#### Backend Dockerfile

```dockerfile
FROM eclipse-temurin:21-jre
ARG JAR
RUN useradd --system --no-create-home app
COPY ${JAR} /app/app.jar
USER app
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
```

#### AI service Dockerfile

```dockerfile
# build context = repository root (app.py loads ../models)
FROM python:3.12-slim
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1
WORKDIR /srv
COPY inference_service/requirements.txt inference_service/requirements.txt
RUN pip install --no-cache-dir --only-binary :all: -r inference_service/requirements.txt
COPY inference_service/*.py inference_service/
COPY models/ models/
RUN useradd --no-create-home app
USER app
WORKDIR /srv/inference_service
EXPOSE 8000
CMD ["python", "-m", "uvicorn", "app:app", "--host", "0.0.0.0", "--port", "8000"]
```

### Frontend Docker configuration

This one works in two steps: it builds the React app, then Nginx serves the result.

#### Frontend Dockerfile

```dockerfile
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json* ./
RUN npm ci --ignore-scripts
COPY . .
ARG VITE_API_BASE_URL=http://localhost:8080
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL}
RUN npm run build

FROM nginxinc/nginx-unprivileged:alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 3000
CMD ["nginx", "-g", "daemon off;"]
```

### Running the Docker containers

1. Build the Java services (from the repository root):
   ```bash
   mvn -DskipTests package
   ```
2. Start everything:
   ```bash
   docker compose up -d --build
   ```
3. Open these pages:

   | Service | Address |
   |---|---|
   | Dashboard | http://localhost:3000 |
   | API gateway | http://localhost:8080 |
   | Eureka | http://localhost:8761 |
   | Grafana | http://localhost:3001 |
   | Prometheus | http://localhost:9090 |
   | Zipkin | http://localhost:9411 |
   | RabbitMQ console | http://localhost:15672 |
   | PostgreSQL | localhost:5432 |

4. Monitor the containers:
   ```bash
   docker compose ps
   docker compose logs -f
   ```
5. Stop the containers:
   ```bash
   docker compose down
   ```

### Environment variables

Copy `.env.example` to `.env` and fill in your own values. Git ignores `.env`, so it stays on your machine.

| Variable | Use |
|---|---|
| `DB_USER`, `DB_PASSWORD` | PostgreSQL account |
| `JWT_SECRET` | signs the tokens (at least 32 characters) |
| `ADMIN_BOOTSTRAP_PASSWORD` | password of the first `admin` account |
| `GRAFANA_PASSWORD` | Grafana password (the default is `admin`, change it) |
| `VITE_API_BASE_URL` | gateway address used by the frontend |

### Before putting it online

If you host it somewhere, change `VITE_API_BASE_URL` to your gateway's public address, turn on HTTPS and set
`energytwin.cookie.secure=true`. Keep the database and RabbitMQ ports closed to the outside, and don't write passwords
in the Dockerfiles.

## Features

What you can do with it:

- Upload your measurements as a CSV file. If some values are missing, we fill them using only what came before.
- Ask for a forecast. TFT is used by default, and you can also pick WaveNet, BiLSTM or BiGRU with attention, GRU or
  LSTM. You get a value and a 90% range around it.
- Run two models side by side, and later see how close the forecasts were.
- Set your own limits and get alerts as they happen.
- Sign in as a normal user or as an admin.

Behind the scenes, events that can't be sent (RabbitMQ is down, for example) wait in the database until it comes back.
Prometheus, Grafana and Zipkin let you see what the services are doing.

## Technical stack

On the web side we use React 18 with TypeScript, Vite, Recharts for the charts and STOMP.js for the WebSocket. Nginx
serves the built app.

On the backend:

- Java 21, Spring Boot 3.3.5, Spring Cloud 2023.0.3
- Spring Cloud Gateway, Eureka, Config Server
- Spring Security, Spring Data JPA, Flyway, Resilience4j
- PostgreSQL 16 and RabbitMQ 3
- Python 3.12, FastAPI and PyTorch 2.9.1 for the models
- Maven, Jenkins and SonarQube

## Backend project structure

1. `common`: code the services share (events, errors, JWT)
2. `config-server`: hands out the settings from `config-repo/`
3. `discovery-server`: the Eureka registry
4. `api-gateway`: the front door; checks the token and limits how many requests you can send
5. `auth-service`: accounts, roles and tokens
6. `meter-service`: buildings, CSV import and measurements
7. `energy-forecast-service`: asks the Python service for forecasts and saves them
8. `threshold-service`: limits and alerts
9. `inference_service`: the Python service (the trained models are in `models/`)

Inside each business service you'll see packages like `controller`, `service`, `repository` and `entity`.

### Additional directories

- `frontend/`: React dashboard
- `monitoring/`: Prometheus and Grafana settings
- `ci/`: Jenkins and SonarQube
- `tests/`: Postman collection and load tests
- `sample-data/`: data to try the import

### Configuration files

`docker-compose.yml`, `docker/Dockerfile`, `pom.xml`, `Jenkinsfile`, `.env.example`, `.gitignore`

### Dependencies

Some of the dependencies in `energy-forecast-service/pom.xml`:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-jpa</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-amqp</artifactId>
</dependency>
<dependency>
    <groupId>io.github.resilience4j</groupId>
    <artifactId>resilience4j-spring-boot3</artifactId>
    <version>2.2.0</version>
</dependency>
```

## Getting started

### Prerequisites

- Git
- Docker Desktop, with at least 8 GB of memory to run everything
- JDK 21 and Maven (on Windows, `start.cmd` builds inside a container if Maven is missing)
- Node.js and Python 3.12, only to develop the frontend or the AI service without Docker

### Setup steps

#### Backend setup

1. Clone the repository:
   ```bash
   git clone https://github.com/Hossam-Nazih/EnergyTwin_Microservices.git
   cd EnergyTwin_Microservices
   ```
2. On Windows, run the start script. It creates `.env` with random passwords.
   ```powershell
   .\start.cmd app
   ```
   Stop it with `.\stop.cmd`.
3. On other systems:
   ```bash
   cp .env.example .env        # then set your own values
   mvn -DskipTests package
   docker compose up --build
   ```
4. Without Docker (H2 database, no RabbitMQ):
   ```bash
   mvn install
   mvn -pl auth-service spring-boot:run -Dspring-boot.run.profiles=dev   # same for the other services
   cd inference_service
   pip install -r requirements.txt
   python -m uvicorn app:app --port 8000
   ```

#### Web setup

```bash
cd frontend
npm install
npm run dev
```

Open http://localhost:3000.

### Try it

1. Sign in as `admin` and add a building with code `B`, a step of 60 minutes and the unit `kW`.
2. Import `sample-data/sample_B_14d.csv`.
3. Create a threshold, then run a forecast.

Note that the models need about a week of data first: 169 hourly values for house B, or 1009 ten-minute values
for house A.

### Continuous integration

Jenkins builds and tests the project, then SonarQube checks the code. See [`ci/`](ci/README.md) for the setup. There
is also a report on [SonarCloud](https://sonarcloud.io/dashboard?id=Hossam-Nazih_EnergyTwin_Microservices).

## Screenshots

| Login | CSV import | Thresholds |
|---|---|---|
| ![Login](assets/screenshots/a_login.png) | ![CSV import](assets/screenshots/b_import.png) | ![Thresholds](assets/screenshots/c_thresholds.png) |

| Alerts | Forecast and live alert | Model comparison |
|---|---|---|
| ![Alerts](assets/screenshots/d_alerts.png) | ![Dashboard](assets/screenshots/e_dashboard.png) | ![Models](assets/screenshots/f_models.png) |

## Video demonstration

Not recorded yet, we'll add it here.

## Contributors

- Hossam Nazih: API gateway, Eureka, config server, `auth-service`, `meter-service`
- Mouad Agdouz: `threshold-service`, React dashboard, monitoring
- Zahira Bennaqt: `energy-forecast-service`, AI service and models, tests and CI

## Contact

Questions? Open an issue or contact
[Hossam Nazih](https://github.com/Hossam-Nazih).

## Contributing

Found a bug or have an idea? Fork the repo, make your change on a new branch and open a pull request.

## Acknowledgments

The models were trained on two public datasets from the UCI Machine Learning Repository:

- *Appliances Energy Prediction* (house A)
- *Individual Household Electric Power Consumption* (house B)
