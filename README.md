# EnergyTwin Smart

*Know your building's consumption before it happens*

## Overview

EnergyTwin Smart tries to guess how much energy a building is going to use next. You pick a limit, and when the guess
goes above it, you get an alert on the dashboard. We wrote the backend as Spring Boot microservices, put the models in
a small Python service and built the dashboard with React.

It's our project for 5IIR at EMSI (group G1). The models were trained on two public datasets from the UCI Machine
Learning Repository: *Appliances Energy Prediction* and *Individual Household Electric Power Consumption*.

## Why EnergyTwin Smart?

It helps you see a peak of consumption before it arrives. The main features are:

### CSV import
Name a building and upload its measurements in Wh or kW. If some values are missing, we fill them using only what came
before.

### Forecasting
You get the next value and a 90% range around it. TFT is used by default, and you can also pick WaveNet, BiLSTM or
BiGRU with attention, GRU or LSTM.

### Thresholds and live alerts
Set a danger limit for each building. When a forecast goes above it, the alert appears without reloading the page.

### Model comparison
Run two models side by side, and later see how close the forecasts were.

### Accounts and security
Users sign in as a normal user or as an admin. The gateway checks the token on every request.

### Monitoring and quality
Prometheus, Grafana and Zipkin show what the services are doing. Jenkins and SonarQube check the code.

## Built With

![Java](https://img.shields.io/badge/Java_21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)
![Python](https://img.shields.io/badge/Python-3776AB?style=for-the-badge&logo=python&logoColor=white)
![FastAPI](https://img.shields.io/badge/FastAPI-009688?style=for-the-badge&logo=fastapi&logoColor=white)
![PyTorch](https://img.shields.io/badge/PyTorch-EE4C2C?style=for-the-badge&logo=pytorch&logoColor=white)
![React](https://img.shields.io/badge/React-61DAFB?style=for-the-badge&logo=react&logoColor=black)
![TypeScript](https://img.shields.io/badge/TypeScript-3178C6?style=for-the-badge&logo=typescript&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
![RabbitMQ](https://img.shields.io/badge/RabbitMQ-FF6600?style=for-the-badge&logo=rabbitmq&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=for-the-badge&logo=docker&logoColor=white)
![Jenkins](https://img.shields.io/badge/Jenkins-D24939?style=for-the-badge&logo=jenkins&logoColor=white)

## Software Architecture

![EnergyTwin Architecture](assets/architecture.png)

The dashboard only talks to the API gateway, with REST calls and a WebSocket for the alerts. The gateway sends each
request to the right service. Eureka lets the services find each other, and the config server gives them their
settings. When one service has news for another, it goes through RabbitMQ. Each business service keeps its data in its
own PostgreSQL database.

| Service | Port | Job |
|---|---|---|
| `api-gateway` | 8080 | the only entrance, checks the token |
| `auth-service` | 8084 | accounts, roles and tokens |
| `meter-service` | 8081 | buildings, CSV import and measurements |
| `energy-forecast-service` | 8082 | asks the Python service for forecasts and saves them |
| `threshold-service` | 8083 | thresholds and alerts |
| `inference_service` | 8000 | the Python models |

## Table of Contents

- [Overview](#overview)
- [Software Architecture](#software-architecture)
- [Swagger API Documentation](#swagger-api-documentation)
- [Getting Started](#getting-started)
  - [Prerequisites](#prerequisites)
  - [Installation](#installation)
- [Usage](#usage)
- [Video](#video)
- [Contributing](#contributing)
- [Contact](#contact)
- [License](#license)

## Swagger API Documentation

Each service documents its API with Swagger UI. Docker only opens the gateway to your machine, so to use Swagger, run
the service you want in dev mode (no Docker, H2 database):

```bash
mvn install -DskipTests
mvn -pl auth-service spring-boot:run -Dspring-boot.run.profiles=dev
```

| Service | Swagger URL |
|---|---|
| auth-service | http://localhost:8084/swagger-ui.html |
| meter-service | http://localhost:8081/swagger-ui.html |
| energy-forecast-service | http://localhost:8082/swagger-ui.html |
| threshold-service | http://localhost:8083/swagger-ui.html |
| AI service (FastAPI) | http://localhost:8000/docs |

<details>
<summary>Swagger screenshots</summary>

**auth-service**

![Swagger auth-service](assets/screenshots/swagger_auth.png)

**meter-service**

![Swagger meter-service](assets/screenshots/swagger_meter.png)

**energy-forecast-service**

![Swagger energy-forecast-service](assets/screenshots/swagger_forecast.png)

**threshold-service**

![Swagger threshold-service](assets/screenshots/swagger_threshold.png)

**AI service**

![Swagger AI service](assets/screenshots/swagger_ai.png)

</details>

The main endpoints, all reached through the gateway:

| Method and path | Use |
|---|---|
| `POST /api/auth/register`, `POST /api/auth/login` | create an account, sign in |
| `GET /api/buildings`, `POST /api/buildings` | list and add buildings |
| `POST /api/data/import` | upload a CSV file |
| `GET /api/observations` | read the measurements |
| `POST /api/predictions`, `POST /api/predictions/compare` | run a forecast, compare two models |
| `GET /api/predictions/accuracy` | see how close the forecasts were |
| `GET, POST, PUT, DELETE /api/thresholds` | manage thresholds |
| `GET /api/alerts`, `PATCH /api/alerts/{id}/ack` | read and acknowledge alerts |

A Postman collection is in [`tests/`](tests/EnergyTwin.postman_collection.json).

## Getting Started

### Prerequisites

- Git
- Docker Desktop, with at least 8 GB of memory to run everything
- JDK 21 and Maven (on Windows, `start.cmd` builds inside a container if Maven is missing)
- Node.js and Python 3.12, only to develop the frontend or the AI service without Docker

### Installation

1. **Clone the repository**
   ```bash
   git clone https://github.com/Hossam-Nazih/EnergyTwin_Microservices.git
   cd EnergyTwin_Microservices
   ```
2. **Environment setup** (not needed with `start.cmd`, which creates `.env` with random passwords)
   ```bash
   cp .env.example .env        # then set your own values
   ```

| Variable | Use |
|---|---|
| `DB_USER`, `DB_PASSWORD` | PostgreSQL account |
| `JWT_SECRET` | signs the tokens (at least 32 characters) |
| `ADMIN_BOOTSTRAP_PASSWORD` | password of the first `admin` account |
| `GRAFANA_PASSWORD` | Grafana password (the default is `admin`, change it) |
| `VITE_API_BASE_URL` | gateway address used by the frontend |

## Usage

Start the whole application. On Windows:

```powershell
.\start.cmd app
```

On other systems:

```bash
mvn -DskipTests package
docker compose up -d --build
```

Follow the logs with `docker compose logs -f`. Stop with `.\stop.cmd` or `docker compose down`.

**Access the application**

| Service | Address |
|---|---|
| Dashboard | http://localhost:3000 |
| API gateway | http://localhost:8080 |
| Eureka | http://localhost:8761 |
| Grafana | http://localhost:3001 |
| Prometheus | http://localhost:9090 |
| Zipkin | http://localhost:9411 |
| RabbitMQ console | http://localhost:15672 |

**Try it**

1. Sign in as `admin` and open **CSV import**. Give the building a name, choose **Household**, pick
   `sample-data/sample_B_14d.csv` and click **Create building and import**.
2. On **Thresholds**, set a danger limit for that building.
3. On **Forecast**, choose the building and run a forecast.

The models need about a week of data first: 169 hourly values for a household, or 1009 ten-minute values for
appliances.

**Screenshots**

| Login | CSV import | Thresholds |
|---|---|---|
| ![Login](assets/screenshots/a_login.png) | ![CSV import](assets/screenshots/b_import.png) | ![Thresholds](assets/screenshots/c_thresholds.png) |

| Alerts | Forecast and live alert | Model comparison |
|---|---|---|
| ![Alerts](assets/screenshots/d_alerts.png) | ![Dashboard](assets/screenshots/e_dashboard.png) | ![Models](assets/screenshots/f_models.png) |

**Continuous integration**

Jenkins builds and tests the project, then SonarQube checks the code. See [`ci/`](ci/README.md) for the setup.

## Video

**Demo video**

Two minutes: import two buildings, set limits, run a forecast, get the alert
and compare two models.

https://github.com/user-attachments/assets/c2580fbc-269f-4cac-ab4e-c3b84f567d25

## Contributing

We welcome contributions:

1. Fork the repository
2. Create a feature branch
3. Commit your changes
4. Push to the branch
5. Open a pull request

## Contact

Questions? Open an issue or contact us.

- [Hossam Nazih](https://github.com/Hossam-Nazih): API gateway, Eureka, config server, `auth-service`, `meter-service`
- Mouad Agdouz: `threshold-service`, React dashboard, monitoring
- Zahira Bennaqt: `energy-forecast-service`, AI service and models, tests and CI

## License

This project is licensed under the MIT License, see the [LICENSE](./LICENSE) file for details.

The dashboard's layout is inspired by Emote Agency's
[renewable energy forecasting dashboard](https://dribbble.com/shots/27762000-Dashboard-Renewable-Energy-Forecasting) on Dribbble.
