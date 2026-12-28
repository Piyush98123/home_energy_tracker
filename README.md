
# Home Energy Tracker

A Java 17 and Spring Boot microservice application for registering users and devices, ingesting energy readings, tracking consumption, generating energy-saving insights, and notifying users when their usage exceeds a configured threshold.

## Application Workflow

```mermaid
flowchart TD
    Client[Client]
    Gateway[API Gateway :9000]
    User[User Service :8080]
    Device[Device Service :8081]
    Ingestion[Ingestion Service :8082]
    Simulator[Mock data simulator]
    Usage[Usage Service :8083]
    Insight[Insight Service :8085]
    Alert[Alert Service :8084]
    KafkaUsage[(Kafka: energy-usage-topic)]
    KafkaAlerts[(Kafka: energy-alerts)]
    Postgres[(PostgreSQL)]
    Influx[(InfluxDB)]
    Ollama[Ollama]
    Mailpit[SMTP / Mailpit]

    Client --> Gateway
    Simulator --> Ingestion
    Gateway --> User
    Gateway --> Device
    Gateway --> Ingestion
    Gateway --> Insight
    Gateway --> Usage

    User <--> Postgres
    Device <--> Postgres
    Ingestion --> KafkaUsage
    KafkaUsage --> Usage
    Usage --> Influx
    Usage --> Device
    Usage --> User
    Usage --> KafkaAlerts
    KafkaAlerts --> Alert
    Alert --> Mailpit
    Alert --> Postgres
    Insight --> Usage
    Usage --> Insight
    Insight --> Ollama
    Insight --> Client
```

### Energy reading and alert flow

1. Register a user with the User Service, then register devices against that user with the Device Service.
2. Submit a reading (`deviceId`, timestamp, and energy usage) to `POST /api/v1/ingestion`. The Ingestion Service publishes it to Kafka topic `energy-usage-topic`.
3. The Usage Service consumes readings and writes `energy_usage` measurements to InfluxDB, tagged by `deviceId`.
4. Every 10 seconds, the Usage Service totals each device's readings from the previous hour, looks up device ownership and user thresholds, and publishes an `AlertingEvent` to `energy-alerts` when a threshold is exceeded.
5. The Alert Service consumes `energy-alerts`, sends an email through its configured mail server, and records the alert and whether sending succeeded.

### Usage and insight flow

- The Usage Service combines InfluxDB readings with device ownership from the Device Service to return per-device consumption for a user and requested number of days.
- The Insight Service requests the previous four days of usage and sends the total to its configured Ollama model to produce saving tips or an overview.

## Services

| Service | Port | Responsibility and primary API |
| --- | ---: | --- |
| **API Gateway** | 9000 | Routes device, user, ingestion, usage, and insight requests to their services. Each route has a service-unavailable fallback. |
| **User Service** | 8080 | Creates, reads, updates, and deletes users, including email, alerting flag, and energy alert threshold. API base: `/api/v1/user` (`POST /`, `GET /{id}`, `PUT /{id}`, `DELETE /{id}`). The current usage threshold job compares the threshold but does not check the alerting flag. |
| **Device Service** | 8081 | Creates, reads, updates, and deletes devices, associates them with user IDs, and lists a user's devices. API base: `/api/v1/device` (`POST /create`, `GET /{id}`, `PUT /{id}`, `DELETE /{id}`, `GET /user/{userId}`). |
| **Ingestion Service** | 8082 | Accepts energy readings at `POST /api/v1/ingestion` and publishes them to `energy-usage-topic`. It also has a scheduled mock-data simulator that submits ten readings every five seconds. |
| **Usage Service** | 8083 | Consumes readings, stores and queries energy measurements in InfluxDB, provides `GET /api/v1/usage/{userId}?days=3`, and periodically checks hourly totals against user thresholds to publish alerts. |
| **Alert Service** | 8084 | Consumes `energy-alerts`, formats and sends email notifications, and persists alert delivery status. |
| **Insight Service** | 8085 | Provides `GET /api/v1/insight/saving-tips/{userId}` and `GET /api/v1/insight/overview/{userId}`. It fetches four days of usage and asks Ollama to generate text insights. |

## Data and Integrations

- **PostgreSQL** stores user, device, and alert data. User schema migrations are in `user-service/src/main/resources/db/migration/`.
- **Kafka** transports readings on `energy-usage-topic` and threshold notifications on `energy-alerts`.
- **InfluxDB** stores time-series `energy_usage` points with `deviceId` tags and an `energyConsumed` field.
- **Ollama** provides generated insight text; the Insight Service configures the `deepseek-coder` model.
- **Mailpit** is available as a local SMTP server for email testing.

## Local Development

Start the supporting infrastructure from the repository root:

```sh
docker compose up -d
```

The Compose file exposes PostgreSQL on host port `5433`, Kafka's host listener on `9094`, Kafka UI on `8070`, InfluxDB on `8072`, and Mailpit on `1025` (SMTP) and `8025` (web UI). Service properties currently use `localhost:5432` for PostgreSQL, so align the JDBC URL with the Compose host port when running services directly on the host.

Ollama is not included in Compose. To use the Insight Service, run Ollama separately and make its configured `deepseek-coder` model available; model auto-pulling is disabled.

Each service is an independent Maven project; there is no root Maven reactor. Run tests from the service directory with `mvn test` (the User Service also includes `./mvnw test`). Start a service with `mvn spring-boot:run` from its module directory.

## GitHub Actions Docker deployment

`.github/workflows/docker-image.yml` runs on every push to `main`. It builds and deploys **only the User Service**; it is separate from the seven-service AWS/ECR Compose deployment described in [deployment.md](deployment.md).

The workflow steps are:

1. Check out the repository and install Java 17.
2. From `user-service/`, run `./mvnw clean package -DskipTests` to create the service JAR. Tests are intentionally skipped in this workflow.
3. Log in to Docker Hub with `DOCKERHUB_USERNAME` and `DOCKERHUB_TOKEN`.
4. Build the root `Dockerfile` with `SERVICE=user-service`, tagging the image as `<Docker Hub username>/spring-boot-home-energy-tracker:latest`.
5. Push that image to Docker Hub.
6. Connect to EC2 over SSH using `EC2_HOST`, `EC2_USER`, and `EC2_SSH_KEY`; pull the image, remove any existing container with the same name, and start the new container with host port `8080` mapped to container port `8080`.

Configure these five repository Actions secrets before enabling the workflow: `DOCKERHUB_USERNAME`, `DOCKERHUB_TOKEN` (a Docker Hub access token), `EC2_HOST`, `EC2_USER`, and `EC2_SSH_KEY` (the private key corresponding to a key authorized on EC2). EC2 must have Docker installed, be able to reach Docker Hub, and allow SSH from the GitHub Actions runner. Open port 8080 only if the service is meant to be directly reachable; otherwise put it behind a suitably configured reverse proxy or load balancer.

**Runtime configuration caveat:** this workflow starts only User Service and does not pass application environment variables or provision its dependencies. User Service's default datasource URL uses `localhost:5432`; inside the container that points to the container itself, not an EC2-hosted or managed PostgreSQL server. Configure a reachable database address and credentials for the container (and ensure the database/schema are available) before treating the deployment as operational. The image uses the mutable `latest` tag, so it does not provide per-commit rollback tracking.

The workflow pulls the image before stopping the currently running container. A failed pull now fails the deployment rather than silently attempting to run a cached image.

## AWS deployment

See [deployment.md](deployment.md) for the Docker, ECR, and EC2 deployment steps, including image builds, runtime configuration, AWS networking, and service startup.

Key implementation areas:

- `api-gateway/src/main/java/com/device/api_gateway/route/` — gateway routes and fallbacks.
- `ingestion-service/src/main/java/com/device/ingestion_service/` — ingestion endpoint, Kafka publisher, and simulator.
- `usage-service/src/main/java/com/device/usage_service/service/UsageService.java` — event processing, InfluxDB access, and threshold checks.
- `alert-service/src/main/java/com/device/alert_service/service/` — alert consumption, email sending, and persistence.
- `insight-service/src/main/java/com/device/insight_service/service/InsightService.java` — usage aggregation request and Ollama prompts.
