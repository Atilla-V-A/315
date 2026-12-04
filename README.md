# Real-Time Shipment Tracking System — Group 4

SENG315 & SENG451 · Fall 2026 · Homework II

A shipment tracking service built with **Spring Boot**. Shipments are created and queried over a
**REST API**, location/status updates are processed asynchronously through **Apache Kafka**, and all
data is persisted to **PostgreSQL** with **Hibernate (Spring Data JPA)**. A web dashboard is served
from the same application.

**Live demo:** https://three15-4f7d.onrender.com
*(free Render instance — the first request after a period of inactivity can take up to a minute while it wakes up)*

---

## Architecture

```
 Browser UI / Postman
        │  HTTP (JSON)
        ▼
 ┌──────────────────────┐   publish    ┌──────────────────────────────┐
 │  API layer           │ ───────────▶ │  Kafka                        │
 │  ShipmentController  │              │  shipment.location-updates    │
 │  validation, errors  │              │  shipment.location-updates.DLT│
 └──────────┬───────────┘              └──────────────┬───────────────┘
            │ create / read                           │ consume
            ▼                                         ▼
 ┌──────────────────────────────────────────────────────────────────┐
 │  Data layer — Hibernate / Spring Data JPA  →  PostgreSQL          │
 │  shipments  1 ─── *  tracking_events                              │
 └──────────────────────────────────────────────────────────────────┘
```

1. **API layer** — validates the request and creates/reads shipments. A location update is not
   written directly: it is published to Kafka and the API answers `202 Accepted`.
2. **Messaging layer** — `LocationUpdateConsumer` reads `shipment.location-updates` and applies the
   update. Temporary failures are retried; messages that still fail go to the dead-letter topic
   `shipment.location-updates.DLT`, where `DeadLetterListener` logs them.
3. **Data layer** — the consumer updates the shipment's current status/location and appends a row to
   its movement history (`tracking_events`).

## Tech stack

| Layer | Technology |
|---|---|
| Language / framework | Java 17+, Spring Boot 4.2.0 |
| API | REST (Spring Web), Jakarta Bean Validation |
| Messaging | Apache Kafka (Spring for Apache Kafka) |
| Data | Hibernate / Spring Data JPA, PostgreSQL |
| UI | Static HTML/CSS/JS served by Spring Boot |
| Deployment | Docker on Render; Aiven for PostgreSQL and Kafka |

## REST API

Base path: `/api/shipments`

| Method | Endpoint | Description | Success | Errors |
|---|---|---|---|---|
| `POST` | `/api/shipments` | Create a shipment | `201 Created` | `400` |
| `GET` | `/api/shipments` | List all shipments | `200 OK` | — |
| `GET` | `/api/shipments/{trackingNumber}` | Shipment with its movement history | `200 OK` | `404` |
| `POST` | `/api/shipments/{trackingNumber}/location` | Send a location/status update (via Kafka) | `202 Accepted` | `400`, `404`, `503` |

**Create a shipment**

```http
POST /api/shipments
Content-Type: application/json

{ "senderName": "Ali", "receiverName": "Ayse", "destinationAddress": "Izmir" }
```

```json
{
  "trackingNumber": "TRK-539C06",
  "status": "CREATED",
  "currentLocation": "Merkez Depo",
  "senderName": "Ali",
  "receiverName": "Ayse",
  "destinationAddress": "Izmir",
  "history": [ { "time": "...", "location": "Merkez Depo", "status": "CREATED" } ]
}
```

**Send a location update**

```http
POST /api/shipments/TRK-539C06/location
Content-Type: application/json

{ "currentLocation": "Manisa", "status": "IN_TRANSIT" }
```

**Error responses**

| Case | Status |
|---|---|
| Missing/blank fields | `400 Bad Request` with a message per field |
| Malformed JSON | `400 Bad Request` |
| Unknown tracking number | `404 Not Found` |
| Kafka unreachable | `503 Service Unavailable` (fails after 5 s instead of hanging) |

## User interface

Open the application root (`/`). The dashboard has four sections:

- **Overview** — shipment counts by status and the list of all shipments
- **Create** — form to create a new shipment
- **Update** — send a location/status update for a tracking number
- **Track** — look up a shipment and see its movement history

## Running locally

Requirements: Java 17+, Docker.

```bash
# 1. Start Kafka, Kafka UI (http://localhost:8081) and PostgreSQL
docker compose up -d

# 2. Run the application (uses the local defaults in application.properties)
./mvnw spring-boot:run
```

The app is then available at http://localhost:8080.

### Tests

```bash
./mvnw test
```

Kafka messaging tests run with an embedded broker. The database integration test
(`ShipmentDataServiceIT`) is opt-in and needs a running PostgreSQL — see [DATA_SETUP.md](DATA_SETUP.md).

## Deployment

The application is packaged with the multi-stage [Dockerfile](Dockerfile) and deployed on
**Render**. It runs with the `prod` profile, which connects to **Aiven** PostgreSQL and Aiven
Kafka (SASL_SSL). No credentials are stored in the repository; they are provided as environment
variables:

| Variable | Purpose |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL connection |
| `KAFKA_BOOTSTRAP_SERVERS`, `KAFKA_USERNAME`, `KAFKA_PASSWORD` | Kafka connection |
| `KAFKA_CA_CERT` | Aiven CA certificate (PEM text) |
| `SIMULATOR_INTERVAL_MS` | Interval of the Kafka keep-alive message (default 60000) |

In production a small keep-alive message is sent to Kafka at a fixed interval so the free Aiven
service stays active; it does not create any shipments.

## Project structure

```
src/main/java/com/example/demo
├── controller   REST endpoints
├── dto          request bodies and validation rules
├── exception    global error handling (400 / 404 / 503)
├── service      business logic, bridge between API, Kafka and data
├── messaging    Kafka topics, producer, consumer, retry / DLT, keep-alive
├── entity       JPA entities: Shipment, TrackingEvent
└── repository   Spring Data JPA repositories
src/main/resources
├── static       web UI
├── application.properties        local configuration
└── application-prod.properties   production (Aiven) configuration
```

## Team

| Member | Layer | Responsibilities |
|---|---|---|
| Atilla Abbas ([@Atilla-V-A](https://github.com/Atilla-V-A)) | API & UI | REST endpoints, validation, error handling, web UI, deployment |
| [@maabmusa7](https://github.com/maabmusa7) | Messaging | Kafka producer/consumer, retry and dead-letter handling, messaging tests |
| [@defnetuncer1](https://github.com/defnetuncer1) | Data | PostgreSQL/Hibernate entities and repositories, integration tests |
