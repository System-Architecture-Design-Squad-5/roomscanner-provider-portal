# Backend: Provider Portal microservices

Spring Boot 3 · Java 21 · Maven multi-module. Matches `PP_BE_Container.drawio` (C4 level 2) and the two component diagrams.

| Module | Diagram element | Port | Owns | Gateway routes |
|---|---|---|---|---|
| `common` | (shared library) | — | — | — |
| `discovery-server` | Service Discovery | 8761 | — | — |
| `api-gateway` | API Gateway | 8080 | — | single entry point |
| `account-service` | account-service | 8081 | `account_db`, Auth Redis | `/auth/**`, `/accounts/**` |
| `catalogue-search-service` | catalogue-search-service | 8082 | `catalogue_db` | `/branches/**`, `/rooms/**`, `/search/**`, `/ratings/**` |
| `booking-payment-service` | booking-payment-service · primary + redundant | 8083 / 8093 | `booking_db` | `/bookings/**`, `/quotes/**`, payment webhooks |
| `pricing-discount-service` | pricing-discount-service | 8084 | `pricing_db` | `/discounts/**` |
| `event-notification-service` | event-notification-service | 8085 | `event_db` | — |
| `pms-subscription-service` | pms-subscription-service | 8086 | `pms_db` | `/pms/**`, subscription webhook |

## Conventions

- Maven groupId `com.roomscanner.pp`. Base package `com.roomscanner.pp.<service>`, for example `com.roomscanner.pp.booking`.
- `spring.application.name` = the folder name, which is also the Eureka service ID used in gateway `lb://` routes.
- Profiles: `local` (services on the host, infra in Docker) and `docker`. Secrets come only from environment variables (see the root `.env.example`).
- Each service owns its database. No service reads another service's database: data moves over Kafka (`pp.*` internal topics, `rs.*` contract topics).
- Schema changes go through Flyway migrations in `src/main/resources/db/migration`.
- Every service except discovery-server: Eureka client, Actuator `/actuator/health`, Bean Validation and the `common` module.

## Build order

`common` → `discovery-server` → `api-gateway` → services. The Maven parent POM and `mvnw` are added in setup step 5.
