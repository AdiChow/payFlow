# PayFlow

PayFlow is a backend-first real-time payment gateway built as a Spring Boot modular monolith. Phase 1 establishes the application foundation only: Maven, Java 21, PostgreSQL configuration, Flyway, Actuator, OpenAPI, Docker support, global error handling, and a basic health API.

## Requirements

- Java 21
- Maven 3.9+
- Docker and Docker Compose

## Local Setup

Start PostgreSQL:

```bash
docker compose up -d postgres
```

Run the application:

```bash
mvn spring-boot:run
```

Health check:

```bash
curl http://localhost:8080/api/health
```

Expected response:

```json
{
  "status": "UP",
  "service": "PayFlow"
}
```

Swagger UI:

```text
http://localhost:8080/swagger-ui.html
```

Actuator health:

```text
http://localhost:8080/actuator/health
```

## Docker Run

Build and run the application with PostgreSQL:

```bash
docker compose up --build
```

Stop containers:

```bash
docker compose down
```

Remove the PostgreSQL volume:

```bash
docker compose down -v
```

## Configuration

Default local database settings:

```text
Database: payflow
Username: payflow
Password: payflow
Port: 5432
```

Environment variables:

```text
SPRING_DATASOURCE_URL
SPRING_DATASOURCE_USERNAME
SPRING_DATASOURCE_PASSWORD
SERVER_PORT
```

## Phase 1 Scope

Included:

- Spring Boot 3.x application
- Java 21 and Maven
- PostgreSQL and Flyway configuration
- Actuator endpoints
- OpenAPI/Swagger configuration
- Dockerfile and Docker Compose
- `GET /api/health`
- Global exception handler
- Standard API error response DTO

Not included yet:

- Payments
- Accounts
- Ledger
- Kafka
- Redis
- Authentication
