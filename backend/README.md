# Backend: Provider Portal microservices

Spring Boot 3.5 · Spring Cloud 2025.0 · Java 21 · Maven multi-module. Matches `PP_BE_Container.drawio` (C4 level 2) and the two component diagrams.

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

Only `common` exists so far. The other modules are added to `<modules>` in `pom.xml` as they are created.

## Build

Needs JDK 21 (`JAVA_HOME`). Maven comes with the wrapper.

```bash
./mvnw verify                 # compile, unit tests (*Test), integration tests (*IT, Testcontainers: Docker must run)
./mvnw test                   # unit tests only
./mvnw -pl common verify      # one module
```

Coverage report: `<module>/target/site/jacoco/index.html`.

## Conventions

- Maven groupId `com.roomscanner.pp`. Base package `com.roomscanner.pp.<service>`, for example `com.roomscanner.pp.booking`.
- `spring.application.name` = the folder name, which is also the Eureka service ID used in gateway `lb://` routes.
- Profiles: `local` (services on the host, infra in Docker) and `docker`. Secrets come only from environment variables (see the root `.env.example`).
- Each service owns its database. No service reads another service's database: data moves over Kafka (`pp.*` internal topics, `rs.*` contract topics).
- Schema changes go through Flyway migrations in `src/main/resources/db/migration` (sharded services: `db/migration/shard` and `db/migration/global`).
- Every service except discovery-server: Eureka client, Actuator `/actuator/health`, Bean Validation and the `common` module.
- Tests: `*Test` for unit tests, `*IT` for tests that need Docker.

## The `common` module

Add the dependency; everything is wired by Spring Boot auto-configuration.

```xml
<dependency>
    <groupId>com.roomscanner.pp</groupId>
    <artifactId>common</artifactId>
</dependency>
```

| Package | What you use | Contract rule |
|---|---|---|
| `kafka.envelope` | `Envelope<T>`, `EnvelopeFactory`, `EnvelopeValidator`, `EnvelopeJson` | Envelope fields and which are required/forbidden on requests, responses and events (`04-kafka.md` §1) |
| `kafka.consumer` | `TopicRule`, `EnvelopeListenerSupport`, `EnvelopeResponder`, `Outcome` | Check `source`/`type`/`replyTo` per topic; reply with the same `correlationId`; replay cached outcomes for 24 h (`processed:*`); 3 local retries then `<topic>.dlq` |
| `kafka.requestreply` | `KafkaRequester`, `KafkaRequest`, `RetryBudget` | `pending:*` record in Redis, resend with new `messageId` and `attempt + 1`, budgets READ / WRITE / RATING / MEMBERSHIP_IN_QUOTE; 503 when retries run out (§3–4) |
| `kafka.config` | `pp.kafka.squad.*`, `pp.kafka.pms.*` | `acks=all`, idempotent producer, offsets committed after processing (§5) |
| `error` | `ApiException`, `CommonErrorCode`, your own `ErrorCode` enum | Standard error body with `error.httpStatus` (`01-conventions.md` §5). REST errors are handled automatically. |
| `money` | `Money(amountMinor, currency)` | Minor units only |
| `tracing` | `TraceContext` | One `traceId` in REST logs (`X-Trace-Id`) and Kafka envelopes. Log pattern: `%X{traceId}` |
| `sharding` | `ShardContext`, `pp.sharding.*` | One schema per shard + `global`; Flyway per schema |

### Answering a CP request

```java
private static final TopicRule SEARCH = TopicRule.requests("rs.search.request.v1", "CP", "rs.search.response.v1",
        "SEARCH_PROVIDERS", "GET_BRANCH", "LIST_ROOMS", "GET_ROOM");

@KafkaListener(topics = "rs.search.request.v1", groupId = "pp-search-service")
void onSearch(ConsumerRecord<String, String> record) {
    Envelope<JsonNode> request = listenerSupport.read(record, SEARCH);   // invalid → retried, then DLQ
    responder.respond(record, request, () -> switch (request.type()) {
        case "GET_ROOM" -> Outcome.ok(roomService.get(json.payload(request, GetRoomRequest.class)));
        // ...
        default -> throw new ApiException(CommonErrorCode.VALIDATION_ERROR, "Unsupported type");
    });
}
```

Throw `ApiException` for a business rejection: it becomes an `ERROR` reply. Any other exception is retried and then dead-lettered.

### Asking CP something

```java
MembershipResult m = requester.call(
        KafkaRequest.of("rs.membership.request.v1", "rs.membership.response.v1", "GET_MEMBERSHIP",
                customerId, new GetMembershipRequest(customerId), RetryBudget.MEMBERSHIP_IN_QUOTE),
        MembershipResult.class);

// The dedicated reply listener hands every reply to the requester:
@KafkaListener(topics = "rs.membership.response.v1", groupId = "pp-membership-reply")
void onReply(ConsumerRecord<String, String> record) {
    requester.onReply(listenerSupport.read(record, MEMBERSHIP_RESPONSE));
}
```

`call` throws `RequestFailedException` (503) when retries run out and `PartnerErrorException` for a final error reply. A write type (`CREATE_QUOTE`, `CREATE_BOOKING`, `CANCEL_BOOKING`) needs `.withIdempotencyKey(...)`.

### Configuration

```yaml
pp:
  kafka:
    squad:
      bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS}
      security-protocol: ${KAFKA_SECURITY_PROTOCOL}      # PLAINTEXT locally, SASL_SSL deployed
      sasl-username: ${KAFKA_SASL_USERNAME:}
      sasl-password: ${KAFKA_SASL_PASSWORD:}
    pms:
      enabled: false                                     # PMS phase B
  sharding:                                              # account, catalogue, booking only
    enabled: true
    shards: [shard_vn, shard_sg]                         # account-service: [shard_0, shard_1]
```

- `EnvelopeResponder` and `KafkaRequester` need Cache Redis (`spring.data.redis.*`).
- With sharding on, set `ShardContext` **before** the `@Transactional` method starts: `ShardContext.call("shard_vn", () -> bookingService.create(cmd))`. Without a shard, queries go to `global`.

## Build order

`common` → `discovery-server` → `api-gateway` → services.
