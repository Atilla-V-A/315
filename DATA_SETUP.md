
# Data Layer Setup

## Overview

The data layer uses Spring Data JPA, Hibernate and PostgreSQL
to persist shipment information and tracking history.

## Prerequisites

- Java 17 or later
- Docker
- Maven Wrapper (included in the project)

## 1. Start PostgreSQL

Create the PostgreSQL container for local development:

```bash
docker run -d \
  --name shipment-postgres \
  -e POSTGRES_DB=shipment_db \
  -e POSTGRES_USER=shipment_user \
  -e POSTGRES_PASSWORD=shipment_dev_password \
  -p 127.0.0.1:5432:5432 \
  -v shipment_pgdata:/var/lib/postgresql/data \
  postgres:17
```

If the container already exists, start it using:

```bash
docker start shipment-postgres
```

Verify that PostgreSQL is ready:

```bash
docker exec shipment-postgres pg_isready \
  -U shipment_user -d shipment_db
```

The named Docker volume preserves database data across
container restarts.

## 2. Configure Environment Variables

The data profile supports the following environment variables:

| Variable | Default value |
|---|---|
| DB_URL | jdbc:postgresql://localhost:5432/shipment_db |
| DB_USERNAME | shipment_user |
| DB_PASSWORD | Required, no default |
| DB_DDL_AUTO | update |
| DB_SHOW_SQL | true |

Set the local development password:

```bash
export DB_PASSWORD=shipment_dev_password
```

The example password is for local development only.
Use secure credentials for online deployment.

## 3. Run the Application

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=data
```

The data profile enables PostgreSQL and Hibernate while
disabling Kafka for independent data layer development.

The existing REST API still uses in-memory storage until
the application layers are integrated.

## 4. Database Structure

### shipments

Stores shipment information, including the tracking number,
sender, receiver, destination, current location and status.

### tracking_events

Stores tracking history, including the event ID, shipment
reference, location, status and event timestamp.

Each shipment can have multiple tracking events.

A composite database index on `shipment_id` and
`occurred_at` supports efficient chronological retrieval
of shipment tracking history.

## 5. Run Integration Tests

Ensure PostgreSQL is running and DB_PASSWORD is configured.

```bash
./mvnw -Dtest=ShipmentDataServiceIT test
```

The ten integration tests cover:

- Shipment creation and initial tracking event
- Retrieval by tracking number
- Retrieval of all shipments
- Location and status updates
- Duplicate event handling
- Unknown shipment handling
- Chronological tracking history
- Out-of-order event handling
- Replayed events after newer updates
- Location updates for nonexistent shipments

Test transactions are rolled back automatically.

Ordinary Maven tests can be executed separately:

```bash
./mvnw test
```

Database integration tests are opt-in.

## 6. Kafka Integration

The Kafka consumer should call:

```java
shipmentDataService.applyLocationUpdate(event);
```

The method accepts LocationUpdateEvent, updates the shipment
and saves the corresponding tracking event in a transaction.

The event ID is used to detect previously processed events.

The data service includes the following reliability mechanisms:

- Pessimistic locking serializes concurrent updates to
  the same shipment.
- Duplicate event IDs are detected to prevent repeated
  processing.
- A database-level unique constraint prevents duplicate
  event records.
- Older events are preserved in the tracking history
  without overwriting a more recent shipment state.
- Shipment updates and tracking event persistence are
  performed within a single transaction.

## 7. Deployment Notes

Database connection settings can be supplied through
environment variables.

Hibernate schema management can be configured through
DB_DDL_AUTO. The validate option requires an existing schema.

SQL logging can be disabled using DB_SHOW_SQL=false.

The final integrated configuration must enable both
Kafka and Hibernate.
