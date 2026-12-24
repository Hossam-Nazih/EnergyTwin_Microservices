<p align="center"><img src="assets/logo.svg" alt="EnergyTwin Smart logo" width="520"></p>

# EnergyTwin Smart: Energy Forecasting and Live Alert Platform ⚡

This platform predicts the next energy consumption value of a building with deep learning models and raises a live
alert when the prediction goes over a limit set by the user. It is made of Java microservices (Spring Boot), a Python
AI service and a React dashboard. EMSI, 5IIR, group G2.

## Table of Contents

- [Software Architecture](#software-architecture-️)
- [Docker Configuration](#docker-configuration-)
- [Features](#features-)
- [Technical Stack](#technical-stack-)
- [Backend Project Structure](#backend-project-structure-)
- [Getting Started](#getting-started-)
- [Screenshots](#screenshots-️)
- [Video Demonstration](#video-demonstration-)
- [Contributors](#contributors-)
- [Contact](#contact-)
- [Contributing](#contributing-)
- [Acknowledgments](#acknowledgments-)

## Software Architecture 🏗️

![EnergyTwin Architecture](assets/architecture.png)

The application uses React for the web dashboard, Spring Boot microservices for the backend, a FastAPI and PyTorch
service for the models, RabbitMQ for events and one PostgreSQL database per business service. The dashboard talks only
to the API gateway, through REST and a WebSocket. Services find each other with Eureka and read their settings from the
config server.

## Docker Configuration 🐳

The project uses Docker to containerize the backend, the AI service and the frontend.

### Backend Docker Configuration

The backend setup includes PostgreSQL, RabbitMQ, the Spring Boot services and the AI service. Main parts of
`docker-compose.yml`:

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

#### AI Service Dockerfile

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

### Frontend Docker Configuration

The React frontend uses a multi-stage build to create a small production image served by Nginx.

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

### Running the Docker Containers

1. **Build the Java services** (from the repository root):
   ```bash
   mvn -DskipTests package
   ```
2. **Start everything:**
   ```bash
   docker compose up -d --build
   ```
3. **Access points:**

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

4. **Monitor the containers:**
   ```bash
   docker compose ps
   docker compose logs -f
   ```
5. **Stop the containers:**
   ```bash
   docker compose down
   ```

### Environment Variables

Copy `.env.example` to `.env` and set your own values. The `.env` file is never committed.

| Variable | Use |
|---|---|
| `DB_USER`, `DB_PASSWORD` | PostgreSQL account |
| `JWT_SECRET` | signs the tokens (at least 32 characters) |
| `ADMIN_BOOTSTRAP_PASSWORD` | password of the first `admin` account |
| `GRAFANA_PASSWORD` | Grafana password (the default is `admin`, change it) |
| `VITE_API_BASE_URL` | gateway address used by the frontend |

### Production Considerations

1. **Frontend:** set `VITE_API_BASE_URL` to the public gateway address and add caching headers in `nginx.conf`.
2. **Security:** keep secrets out of Dockerfiles, serve the site with HTTPS and set `energytwin.cookie.secure=true`,
   and do not publish the database or the message broker.

## Features 🌟

- **Forecasting** with six deep learning models: TFT (default), WaveNet, BiLSTM and BiGRU with attention, GRU, LSTM.
- **90% interval** for every forecast.
- **Model comparison** and accuracy of past forecasts.
- **CSV import** of measurements, with missing values filled from past values only.
- **Thresholds and live alerts** by WebSocket.
- **Authentication and roles** with JWT and an `HttpOnly` refresh cookie.
- **No lost events**: services keep events in their database and retry if RabbitMQ is down.
- **Monitoring** with Prometheus, Grafana and Zipkin.

## Technical Stack 🛠

### Frontend (Web)

- React 18 and TypeScript
- Vite
- Recharts
- STOMP.js for the WebSocket
- Nginx

### Backend

- Java 21, Spring Boot 3.3.5, Spring Cloud 2023.0.3
- Spring Cloud Gateway, Eureka, Config Server
- Spring Security, Spring Data JPA, Flyway, Resilience4j
- PostgreSQL 16, RabbitMQ 3
- Python 3.12, FastAPI, PyTorch 2.9.1
- Maven, Jenkins, SonarQube

## Backend Project Structure 📂

1. **`common`**: shared events, error format and JWT code.
2. **`config-server`**: serves the settings of `config-repo/`.
3. **`discovery-server`**: Eureka registry.
4. **`api-gateway`**: single entry point with JWT check, CORS, request id and rate limit.
5. **`auth-service`**: users, roles and tokens.
6. **`meter-service`**: buildings, CSV import and measurements.
7. **`energy-forecast-service`**: calls the AI service and archives forecasts.
8. **`threshold-service`**: limits, alerts and WebSocket.
9. **`inference_service`**: Python AI service; the trained models are in `models/`.

A business service is organised in packages such as `controller`, `service`, `repository`, `entity`, `dto`,
`events` and `config`.

### Additional Directories

- `frontend/`: React dashboard
- `monitoring/`: Prometheus and Grafana settings
- `ci/`: Jenkins and SonarQube
- `tests/`: Postman collection and load tests
- `sample-data/`: data to try the import

### Configuration Files

`docker-compose.yml`, `docker/Dockerfile`, `pom.xml`, `Jenkinsfile`, `.env.example`, `.gitignore`

### Dependencies

Main dependencies of `energy-forecast-service/pom.xml`:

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

## Getting Started 🚀

### Prerequisites

- Git
- Docker Desktop, with at least 8 GB of memory to run everything
- JDK 21 and Maven (on Windows, `start.cmd` builds inside a container if Maven is missing)
- Node.js and Python 3.12, only to develop the frontend or the AI service without Docker

### Setup Steps

#### Backend Setup

1. **Clone the repository:**
   ```bash
   git clone https://github.com/Hossam-Nazih/EnergyTwin_Microservices.git
   cd EnergyTwin_Microservices
   ```
2. **Windows: start the application.** The script creates `.env` with random passwords.
   ```powershell
   .\start.cmd app
   ```
   Stop it with `.\stop.cmd`.
3. **Other systems:**
   ```bash
   cp .env.example .env        # then set your own values
   mvn -DskipTests package
   docker compose up --build
   ```
4. **Without Docker** (H2 database, no broker):
   ```bash
   mvn install
   mvn -pl auth-service spring-boot:run -Dspring-boot.run.profiles=dev   # same for the other services
   cd inference_service
   pip install -r requirements.txt
   python -m uvicorn app:app --port 8000
   ```

#### Web Setup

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

The models need at least one week of measurements (169 hourly values for house B, 1009 ten-minute values for house A).

### Continuous Integration

The `Jenkinsfile` builds and tests the project, then runs the SonarQube analysis and quality gate. Setup:
[`ci/`](ci/README.md). The code is also analysed on
[SonarCloud](https://sonarcloud.io/dashboard?id=Hossam-Nazih_EnergyTwin_Microservices).

## Screenshots 🖼️

| Login | CSV import | Thresholds |
|---|---|---|
| ![Login](assets/screenshots/a_login.png) | ![CSV import](assets/screenshots/b_import.png) | ![Thresholds](assets/screenshots/c_thresholds.png) |

| Alerts | Forecast and live alert | Model comparison |
|---|---|---|
| ![Alerts](assets/screenshots/d_alerts.png) | ![Dashboard](assets/screenshots/e_dashboard.png) | ![Models](assets/screenshots/f_models.png) |

## Video Demonstration 🎥

The video is not recorded yet.

## Contributors 👥

- Hossam Nazih: API gateway, Eureka, config server, `auth-service`, `meter-service`
- Mouad Agdouz: `threshold-service`, React dashboard, monitoring
- Zahira Bennaqt: `energy-forecast-service`, AI service and models, tests and CI

## Contact 📧

For any question, open an issue on this repository or contact
[Hossam Nazih](https://github.com/Hossam-Nazih).

## Contributing 🤝

We welcome contributions. Please follow these steps:

1. Fork the repository
2. Create a feature branch
3. Commit your changes
4. Push to the branch
5. Submit a pull request

## Acknowledgments 🙏

- *Appliances Energy Prediction* dataset, UCI Machine Learning Repository (house A)
- *Individual Household Electric Power Consumption* dataset, UCI Machine Learning Repository (house B)
