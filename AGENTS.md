# Repository Guide

## Architecture

- This is a Java 17/Spring Boot 4.2 microservice workspace with one Maven module per service: `api-gateway`, `ingestion-service`, `usage-service`, `device-service`, `user-service`, `insight-service`, and `alert-service`.
- Start local infrastructure with `docker compose up -d` from the repository root; `docker-compose.yml` defines PostgreSQL, Kafka/KRaft, Kafka UI, InfluxDB, and Mailpit.
- Service ports are gateway `9000`, user `8080`, device `8081`, ingestion `8082`, usage `8083`, alert `8084`, and insight `8085`.
- The main data flow is ingestion API -> `energy-usage-topic` -> usage-service -> InfluxDB; usage-service also reads/writes device/user HTTP clients and publishes threshold alerts to `energy-alerts` -> alert-service.
- API gateways proxy `/api/v1/{device,user,ingestion,insight}/**` to the corresponding localhost service and expose fallback routes on service failure.
- PostgreSQL holds user/device/JPA data and Flyway migrations live in `user-service/src/main/resources/db/migration/`; InfluxDB stores usage measurements.

## Working in a Module

- No root `pom.xml` exists. Change into the exact module directory before running Maven commands.
- Run `./mvnw test` in `user-service` (it has the wrapper); run `mvn test` in the other modules.
- Run a single test with `mvn -Dtest=ClassNameTest test`; run a module with `mvn spring-boot:run`.
- Use `mvn test` after code changes and `docker compose up -d` before integration tests that require Kafka, PostgreSQL, or InfluxDB.
- Preserve Java 17 compatibility and Spring Boot 4.2 APIs; check neighboring modules for the dependency and annotation patterns already in use.

## Code Patterns

- Use constructor injection for Spring dependencies and Lombok `@Builder`/records for DTO-style values consistently with existing classes.
- Controllers use `@RestController`, `@RequestMapping("/api/v1/<domain>")`, and return `ResponseEntity` where the surrounding controller does.
- Domain modules separate `controller`, `service`, `dto` or `modal`, `entity`, and `repository` packages; keep HTTP DTOs separate from JPA entities.
- Declarative HTTP clients are interfaces in `client/` and are registered with `@ImportHttpServices` in the application class.
- Kafka JSON settings use `spring.kafka.*` properties; update matching producer/consumer event classes and trusted/type-mapping settings together.
- Keep topic names synchronized across publishers and `@KafkaListener` declarations: `energy-usage-topic` and `energy-alerts`.
- Gateway route changes belong in `api-gateway/src/main/java/com/device/api_gateway/route/`; retain per-service fallback routes.

## Configuration and Integration Points

- Edit service endpoints and credentials in each module's `src/main/resources/application.properties`, not in Java constants.
- Kafka external host listener is `localhost:9094`; the internal Docker listener is `kafka:9092`. Kafka UI is available on host port `8070`.
- PostgreSQL is published on host port `5433`; InfluxDB is on `8072`, with organization `salaryjugaad`, bucket `usage-bucket`, and token `my-token` in local configuration.
- Mailpit receives alert emails on host ports `1025` (SMTP) and `8025` (UI). Verify `alert-service` mail configuration before changing `EmailService`.
- The compose PostgreSQL port is not the default `5432`; verify host URLs when debugging datasource connection failures.
- Existing tests are mostly `@SpringBootTest` context-load tests. Add focused unit tests for event, DTO, repository, or service behavior rather than duplicating context checks.

## Key Files

- `docker-compose.yml`: local infrastructure and published ports.
- `usage-service/src/main/java/com/device/usage_service/service/UsageService.java`: Kafka consumption, Flux queries, threshold scheduling, and alert publication.
- `api-gateway/src/main/java/com/device/api_gateway/route/`: gateway routing and fallback behavior.
- `docker/postgresql/init.sql` and `user-service/src/main/resources/db/migration/`: database initialization and schema evolution.
- `*/src/main/resources/application.properties`: per-service ports, dependencies, Kafka, JPA, and external service configuration.
