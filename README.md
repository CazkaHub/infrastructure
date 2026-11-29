# CAZKA Infrastructure — Centralized Configuration Server

CAZKA Infrastructure is a centralized **Spring Cloud Config Server** built on **Spring Boot 4.1** and **Java 25**. It serves shared, composable YAML configuration profiles to CAZKA microservices and resolves `${...}` placeholders directly on the server using values fetched from **AWS Secrets Manager** (or any higher-precedence backend).

---

## Tech Stack

- **Runtime:** Java 25 (Virtual Threads enabled)
- **Framework:** Spring Boot 4.1.1, Spring Cloud Config Server (`2025.1.5`)
- **Secrets Backend:** AWS SDK v2 Secrets Manager (`software.amazon.awssdk:secretsmanager`)
- **Observability:** Spring Boot Actuator, Micrometer + OTLP Metrics & OpenTelemetry Tracing, Logback + Logstash JSON Encoder
- **Code Formatting:** Spotless (`google-java-format` AOSP style)

---

## Architecture Overview

This repository separates **Config Server runtime settings** from **shared client configuration profiles**:

| Path | Purpose |
|---|---|
| [`src/main/resources/application.yml`](./src/main/resources/application.yml) | Runtime configuration for the Config Server itself (HTTP port `8888`, active backend profiles `native` / `git` / `awssecretsmanager`, Actuator endpoints, logging). |
| [`config/`](./config) | Shared, profile-scoped YAML files served to downstream microservices. Each service imports only the profiles it needs. |
| [`src/main/java/com/cazka/infrastructure/config/PlaceholderResolvingEnvironmentRepository.java`](./src/main/java/com/cazka/infrastructure/config/PlaceholderResolvingEnvironmentRepository.java) | `@Primary` composite `EnvironmentRepository` that resolves `${...}` placeholders on the server before returning the `Environment` payload. |
| [`src/main/java/com/cazka/infrastructure/observability/`](./src/main/java/com/cazka/infrastructure/observability) | Per-request HTTP access logging (`ConfigRequestLoggingFilter`) and custom Micrometer metrics (`ConfigServerMetrics`). |

### Shared Configuration Profiles (`config/`)

| Profile | File | Responsibility |
|---|---|---|
| `postgres` | [`config/application-postgres.yml`](./config/application-postgres.yml) | PostgreSQL datasource URL/credentials, HikariCP pool sizing, Hibernate `ddl-auto: validate`, UTC+7 (`Asia/Jakarta`) JDBC timezone. |
| `aws-iot` | [`config/application-aws-iot.yml`](./config/application-aws-iot.yml) | AWS IoT Core MQTT endpoint (`8883`), device policy name, and PEM-encoded mTLS certificate material. |
| `jwt` | [`config/application-jwt.yml`](./config/application-jwt.yml) | RS256 JWT issuer, access/refresh token TTLs, and RSA public/private keys. |
| `observability` | [`config/application-observability.yml`](./config/application-observability.yml) | Virtual threads, Jackson UTC serialization, HTTP client timeouts/retries, CloudWatch log-group conventions, and OTLP metrics/tracing export. |

---

## How Server-Side Secret Injection Works

By default, Spring Cloud Config Server's `CompositeEnvironmentRepository` returns each backend's `PropertySource` as-is (AWS Secrets Manager at `order: 1`, Git at `order: 2`) without substituting `${...}` placeholders inside `GET /{application}/{profiles}` responses.

`PlaceholderResolvingEnvironmentRepository` solves this cleanly with **zero extra configuration or extra secret keys**:

1. **Composite Fetch:** Delegates to `SearchPathCompositeEnvironmentRepository` so AWS Secrets Manager (`order: 1`) always takes precedence over Git/native YAML (`order: 2`).
2. **Server-Side Resolution:** Uses Spring's `PropertyPlaceholderHelper` to replace `${key}` / `${key:default}` placeholders across all property sources (handling both plain `application/json` and origin-tracked `application/vnd.spring-cloud.config-server.v2+json` responses, as well as flat dotted keys and nested JSON secrets).
   - For example, when AWS Secrets Manager provides `"cazka.postgres.host": "cazka-pg18.xxxx.ap-southeast-1.rds.amazonaws.com"`:
     ```yaml
     spring:
       datasource:
         url: jdbc:postgresql://${cazka.postgres.host:localhost}:${cazka.postgres.port:5432}/${cazka.postgres.database:cazka}
     ```
     is served to microservices as:
     ```text
     jdbc:postgresql://cazka-pg18.xxxx.ap-southeast-1.rds.amazonaws.com:5432/cazka
     ```
3. **Safe Local Fallbacks:** If a placeholder key is not defined in any loaded backend (for example during local `native` development without AWS Secrets Manager), the `${key:default}` expression is left intact so downstream Spring Boot services automatically fall back to the default (e.g. `localhost`) or allow local environment variable overrides.

### AWS Secrets Manager Secret Format

With `CAZKA_CONFIG_SERVER_PROFILES=git,awssecretsmanager` and `CAZKA_AWS_SECRETS_PREFIX=/cazka/development`, Spring Cloud Config Server reads secrets using its standard naming convention:

- Shared across all services: `/cazka/development/application/`
- Shared per profile: `/cazka/development/application-postgres/`, `/cazka/development/application-aws-iot/`, `/cazka/development/application-jwt/`
- Service-specific: `/cazka/development/<service-name>/`, `/cazka/development/<service-name>-<profile>/`

Store only the actual secret keys matching the placeholders in `config/application-*.yml`—no extra marker keys are required:

```json
{
  "cazka.postgres.host": "cazka-pg18.xxxx.ap-southeast-1.rds.amazonaws.com",
  "cazka.postgres.port": "5432",
  "cazka.postgres.database": "cazka",
  "cazka.postgres.username": "cazka_user",
  "cazka.postgres.password": "replace-with-secret",
  "cazka.aws.iot.endpoint": "xxxxxx-ats.iot.ap-southeast-1.amazonaws.com",
  "cazka.aws.iot.root-ca-pem": "-----BEGIN CERTIFICATE-----\n...\n-----END CERTIFICATE-----",
  "cazka.aws.iot.certificate-pem": "-----BEGIN CERTIFICATE-----\n...\n-----END CERTIFICATE-----",
  "cazka.aws.iot.private-key-pem": "-----BEGIN RSA PRIVATE KEY-----\n...\n-----END RSA PRIVATE KEY-----",
  "cazka.jwt.public-key": "-----BEGIN PUBLIC KEY-----\n...\n-----END PUBLIC KEY-----",
  "cazka.jwt.private-key": "-----BEGIN PRIVATE KEY-----\n...\n-----END PRIVATE KEY-----"
}
```

---

## Logging & Metrics (Observability)

### Toggle JSON vs. Plain Console Logging

Logback output format is controlled by the `CAZKA_LOG_JSON_ENABLED` environment variable (`cazka.logging.json.enabled`, default `true`):

- `CAZKA_LOG_JSON_ENABLED=true` — Emits structured UTC+7 (`Asia/Jakarta`) JSON logs via `LogstashEncoder` with allowlisted MDC fields (`requestId`, `traceId`, `spanId`, `operation`, `clientApp`, `clientIp`, `httpMethod`, `httpPath`, `httpStatus`, `durationMs`, `outcome`, `errorCode`). Recommended for container/CloudWatch deployments.
- `CAZKA_LOG_JSON_ENABLED=false` — Emits standard human-readable Spring Boot console logs. Recommended for local development.

### Request Access Logging

Every configuration hit from a client microservice is logged by `ConfigRequestLoggingFilter` (excluding `/actuator/**` health probes) with HTTP method, path, application name, client IP, status, outcome, and duration. `PlaceholderResolvingEnvironmentRepository` also logs resolved and deferred placeholder counts. Secret values and `Authorization` headers are never logged.

### Micrometer Metrics

Alongside standard JVM and Spring Boot HTTP metrics (`http.server.requests`), the Config Server publishes custom Micrometer meters exposed at `/actuator/metrics` and exported via OTLP when configured:

| Metric | Type | Tags | Description |
|---|---|---|---|
| `cazka.config.requests` | Timer | `application`, `method`, `status`, `outcome` | Count and latency of incoming configuration requests from client microservices. |
| `cazka.config.environment.resolution` | Timer | `application`, `outcome` | Time spent assembling backend repositories and resolving placeholders. |
| `cazka.config.placeholders.resolved` | Counter | `application` | Number of placeholders resolved on the server. |
| `cazka.config.placeholders.deferred` | Counter | `application` | Number of placeholders left for client-side defaults or overrides. |

---

## Environment Variables

Deployment properties for the `git` and `awssecretsmanager` profiles intentionally have no hardcoded defaults and must be injected by the runtime environment or CI/CD pipeline.

| Environment Variable | Required In Deployment | Default (Local) | Description |
|---|---|---|---|
| `CAZKA_CONFIG_SERVER_PROFILES` | Yes | `native` | Active Spring profiles. Use `git,awssecretsmanager` in deployed environments. |
| `CAZKA_CONFIG_GIT_URI` | Yes (`git`) | — | Git repository URI containing the `config/` directory. |
| `CAZKA_CONFIG_GIT_USERNAME` | Yes (`git`, private repo) | — | Git authentication username. |
| `CAZKA_CONFIG_GIT_PASSWORD` | Yes (`git`, private repo) | — | Git personal access token / password. |
| `CAZKA_CONFIG_GIT_DEFAULT_LABEL` | Yes (`git`) | — | Default Git branch or tag (e.g., `main`). |
| `CAZKA_CONFIG_GIT_SEARCH_PATHS` | Yes (`git`) | — | Folder path(s) inside the Git repository (e.g., `config`). |
| `CAZKA_CONFIG_GIT_REFRESH_RATE` | No | `15` | Minimum interval (seconds) between Git repository fetches. |
| `CAZKA_AWS_REGION` | Yes (`awssecretsmanager`) | — | AWS region for Secrets Manager (e.g., `ap-southeast-1`). |
| `CAZKA_AWS_SECRETS_PREFIX` | Yes (`awssecretsmanager`) | — | Prefix path for secrets in AWS Secrets Manager (e.g., `/cazka/development`). |
| `CAZKA_SERVER_PORT` | No | `8888` | HTTP listen port for the Config Server. |
| `CAZKA_LOG_JSON_ENABLED` | No | `true` | Enables (`true`) or disables (`false`) Logback JSON console formatting. |
| `CAZKA_LOG_LEVEL_ROOT` | No | `INFO` | Root logger level. |
| `CAZKA_LOG_LEVEL_APP` | No | `INFO` | Logger level for `com.cazka`. |
| `CAZKA_LOG_LEVEL_CONFIG` | No | `INFO` | Logger level for `org.springframework.cloud.config`. |

---

## Local Development & Verification

```bash
# Run locally with native profile (reads ./config directly) and plain console logs
CAZKA_LOG_JSON_ENABLED=false ./mvnw spring-boot:run

# Run test suite
./mvnw test

# Verify or apply Spotless Java code formatting (Google Java Format AOSP)
./mvnw spotless:check
./mvnw spotless:apply
```

Query a service configuration locally:

```bash
curl -s http://localhost:8888/device-registry-service/postgres,aws-iot,jwt,observability | jq
```

Inspect health and custom metrics:

```bash
curl -s http://localhost:8888/actuator/health
curl -s http://localhost:8888/actuator/metrics/cazka.config.requests | jq
curl -s http://localhost:8888/actuator/metrics/cazka.config.placeholders.resolved | jq
```

---

## Docker Build & Run

The [`Dockerfile`](./Dockerfile) uses a multi-stage build producing a layered Spring Boot JAR running on `eclipse-temurin:25-jre-alpine` as a non-root user (`cazka:10001`).

```bash
# Build image
docker build -t cazka-infrastructure:latest .

# Run container in Git + AWS Secrets Manager mode
docker run -d --name cazka-config-server -p 8888:8888 \
  -e CAZKA_CONFIG_SERVER_PROFILES="git,awssecretsmanager" \
  -e CAZKA_CONFIG_GIT_URI="https://github.com/CazkaHub/infrastructure.git" \
  -e CAZKA_CONFIG_GIT_USERNAME="<git-user>" \
  -e CAZKA_CONFIG_GIT_PASSWORD="<git-token>" \
  -e CAZKA_CONFIG_GIT_DEFAULT_LABEL="main" \
  -e CAZKA_CONFIG_GIT_SEARCH_PATHS="config" \
  -e CAZKA_AWS_REGION="ap-southeast-1" \
  -e CAZKA_AWS_SECRETS_PREFIX="/cazka/development" \
  -e CAZKA_LOG_JSON_ENABLED="true" \
  cazka-infrastructure:latest
```

---

## Client Microservice Integration

Add `org.springframework.cloud:spring-cloud-starter-config` to each microservice and import only the shared profiles it needs:

```yaml
server:
  port: 8082

spring:
  application:
    name: device-registry-service
  config:
    import: "configserver:${CAZKA_CONFIG_SERVER_URI:http://localhost:8888}"
  cloud:
    config:
      profile: postgres,aws-iot,jwt,observability
```
