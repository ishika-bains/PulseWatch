# PulseWatch – Network & Application Experience Monitor

PulseWatch is a Spring Boot backend platform for registering monitored HTTP endpoints, tracking availability and response latency, detecting incidents, and surfacing historical reliability metrics.

## Tech Stack

- **Java:** 27
- **Framework:** Spring Boot 4.2.0
- **Build Tool:** Apache Maven (with Maven Wrapper)
- **Web & Validation:** Spring Web MVC, Jakarta Bean Validation
- **Persistence:** Spring Data JPA, Hibernate, H2 Database (in-memory for development)
- **Observability:** Spring Boot Actuator
- **Testing:** JUnit 5, Mockito, Spring Boot Test

## Project Structure

```text
src/main/java/com/pulsewatch
├── PulsewatchApplication.java      # Spring Boot entry point
├── config                          # Application & scheduling configuration
├── controller                      # REST API controllers
├── service                         # Business logic services
├── repository                      # Spring Data JPA repositories
├── entity                          # JPA domain entities
├── dto                             # Request and response records
├── exception                       # Custom exceptions & global handler
└── scheduler                       # Scheduled monitoring triggers
```

## Prerequisites

- Java JDK 27 (`JAVA_HOME` pointing to JDK 27)
- Apache Maven 3.10+ (or use the included Maven Wrapper `mvnw.cmd` / `./mvnw`)

## Running Locally

Using Maven Wrapper on Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Or using installed Maven:

```powershell
mvn spring-boot:run
```

Once started on default port `8080`:

- Application Status API: `GET http://localhost:8080/api/status`
- Actuator Health: `GET http://localhost:8080/actuator/health`
- Actuator Info: `GET http://localhost:8080/actuator/info`
- H2 Console: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:pulsewatchdb`, User: `sa`, Password: empty)

## Running Tests

```powershell
.\mvnw.cmd test
```
