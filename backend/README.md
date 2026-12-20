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
| `event-notification-service` | event-notification-service | 8085 | `event_db` | — (Kafka only) |
| `pms-subscription-service` | pms-subscription-service | 8086 | `pms_db` | `/pms/**`, subscription webhook |

The six services are skeletons: configuration, Flyway baseline, health check and one `GET <base>/ping` endpoint that proves routing (`/accounts/ping`, `/branches/ping`, `/bookings/ping`, `/discounts/ping`, `/pms/ping`; event-notification: `http://localhost:8085/events/ping`). Delete `web/PingController` once a service has real endpoints.

Kafka listeners so far (skeletons, proven by the [smoke test](../docs/smoke-test/README.md)):

| Service | Topic | Group | Does |
|---|---|---|---|
| catalogue-search | `rs.search.request.v1` | `pp-search-service` | Answers CP on `rs.search.response.v1`: empty `SEARCH_PROVIDERS` / `LIST_ROOMS` results, `RESOURCE_NOT_FOUND` for `GET_BRANCH` / `GET_ROOM` until the catalogue has data |
| booking-payment | `pp.room.events.v1` | `pp-booking-service` | Logs room events |
| pricing-discount | `pp.room.events.v1` | `pp-pricing-service` | Logs room events |

One consumer group per service: all instances of a service share it, so each message is handled once per service.

## Run locally

1. Infra up and `.env` filled in (root [README](../README.md#quick-start-local-infrastructure)). Services read the repo-root `.env` themselves (`local` profile), from any working directory.
2. Once, and after every change to `common`: `./mvnw -q install -DskipTests`
3. Start `discovery-server` first, then the gateway and the services you need, each in its own terminal (or run the `*Application` class in the IDE):

   ```bash
   ./mvnw -pl discovery-server spring-boot:run
   ./mvnw -pl api-gateway spring-boot:run
   ./mvnw -pl booking-payment-service spring-boot:run
   SERVER_PORT=8093 ./mvnw -pl booking-payment-service spring-boot:run   # second booking instance (PP-BOOK-U01)
   ```

4. Check: Eureka dashboard http://localhost:8761 (`EUREKA_USER` / `EUREKA_PASSWORD`) lists the instances, and `curl localhost:8080/bookings/ping` answers through the gateway. Stop one booking instance: GET requests keep working on the other.

Port already taken (e.g. by another project on 8080–8082)? Start that module with `SERVER_PORT=<free port>`; if it is the gateway, also change `VITE_API_BASE_URL` for the frontend.

## API gateway

| Concern | Setting |
|---|---|
| Routing | `lb://<service>` through Eureka; routes in `api-gateway/src/main/resources/application.yml` |
| Rate limit (BE-U04) | Scope: per provider (per client IP before sign-in), all routes together. Threshold: **100 requests in any 60 s** (sliding window). Login and register: **20 per 60 s per IP**. Over the limit: `429` with `Retry-After`. State in Cache Redis `request_rate_limiter.*`. |
| Login circuit breaker | 10-call window, opens at 50 % failures (5xx and timeouts only; `401` is not a failure), 30 s open, 3 trial calls. Open: `503 SERVICE_UNAVAILABLE`. |
| No instance / service down | `503 SERVICE_UNAVAILABLE` in the standard error format. GET requests retry another instance. |
| Trace ID | `X-Trace-Id` created if missing, passed to the service and returned to the client |
| CORS | `GATEWAY_ALLOWED_ORIGINS` (default `http://localhost:5173`), credentials allowed |
| Access token | `GATEWAY_AUTH_ENABLED=false` until account-service issues tokens. When on: `Authorization: Bearer <JWE>`, else `401`. Any client-sent `X-Provider-Id` is always removed. |

**Token format (for account-service):** compact JWE, `alg=dir`, `enc=A256GCM`, key = base64-decoded `JWE_ENCRYPTION_KEY` (32 bytes). Claims: `sub` = provider ID (forwarded as `X-Provider-Id`), `jti` (revoke by setting `revoked:{jti}` in Auth Redis with a TTL until `exp`), `exp`, `iat`. Public paths without a token: `/auth/login`, `/auth/register`, `/auth/refresh`, `/auth/activate/**`, `/auth/sso/**`, `/webhooks/**`.

## Provider sign-in lockout

The account service stores the lockout in Auth Redis by provider ID, not by email or phone. Five failed password checks in a rolling 60-second window lock the provider for 15 minutes; attempts while locked do not extend the lock. Redis owns the clock and the atomic update. Deploy the updated Auth Redis ACL template and restart Redis to apply the account service's `TIME` permission. Keep Auth Redis private and do not configure eviction of lockout keys. Redis replays the append-only file with the default user's permissions; this user has replay permissions but is disabled and has no password. Do not enable it. The Compose health check authenticates as `account-service`.

Sign-in must deny access if it cannot check the lock or record a failure. A supported password reset should clear the same lock and failure window **after** the new password commits. If the clear cannot be confirmed, do not report that the account was unlocked. This change provides the clear operation, not a password reset flow.

Run `./mvnw -pl account-service -am verify` with JDK 21 and Docker. `AccountLockoutIT` uses the deployment ACL and independent Redis clients to cover the threshold, account isolation, concurrency, and expiry. It also checks that the gateway's Auth Redis user cannot read lockout state. `AuthRedisPersistenceIT` verifies that a restart preserves pending failures and active locks and that unauthenticated connections are refused. The tests assert the 15-minute TTL, then shorten a separate lock to exercise expiry. This is not staging or target deployment evidence.

After #189 wires the policy into deployed sign-in, use disposable accounts in staging and the target Docker environment. Alternate five wrong passwords across the same provider's email and phone within 60 seconds; confirm an unrelated provider is unaffected. Check that correct credentials are denied on both identifiers across available instances, that denied attempts do not extend the lock, and that sign-in succeeds after natural expiry. If a supported password reset is available, verify separately that it clears a new lock without an administrative Redis edit. Record the deployed revision and redacted results on [#257](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/257).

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
      auto-startup: true                                 # tests without a broker set false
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

## Adding a table

Write `V2__<what>.sql` next to the service's `V1__baseline.sql` (sharded services: in `db/migration/shard` for per-shard tables, `db/migration/global` for global ones). Never edit a migration that is already on `main`.
