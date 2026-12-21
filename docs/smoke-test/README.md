# Smoke test: the whole stack talks to itself

Four checks show that the setup works end to end before any feature is built. Take one screenshot per step marked 📸 and save it in [`screenshots/`](screenshots/) with the file name given. They are evidence for the Staging stage and the interview.

The same checks also run automatically in CI: `SearchRequestListenerKafkaIT` (contract reply and DLQ against a real Kafka), `RoomEventsListenerTest` (booking, pricing), `GatewayRoutingIT` (routing, CORS, trace ID) and `StatusPage.test.tsx`.

For narrower account-service checks, see [provider registration, activation, and resend](provider-registration.md) and [provider login](provider-login.md). The local registration walkthrough uses Mailpit and does not require Kafka or the frontend.

## Before you start

1. `.env` is filled in and the infra is up (root [README](../../README.md#quick-start-local-infrastructure)). Ports 8080–8084, 8093, 8761, 6379, 6380, 9092 and 8090 must be free.
2. Build once: `cd backend && ./mvnw -q install -DskipTests`
3. Start each in its own terminal, from `backend/`:

   ```bash
   ./mvnw -pl discovery-server spring-boot:run
   ./mvnw -pl api-gateway spring-boot:run
   ./mvnw -pl account-service spring-boot:run
   ./mvnw -pl catalogue-search-service spring-boot:run
   ./mvnw -pl booking-payment-service spring-boot:run
   SERVER_PORT=8093 ./mvnw -pl booking-payment-service spring-boot:run
   ./mvnw -pl pricing-discount-service spring-boot:run
   ./mvnw -pl pms-subscription-service spring-boot:run
   ```

4. Frontend: `cd frontend && npm run dev`
5. Wait until http://localhost:8761 (Eureka, `EUREKA_USER` / `EUREKA_PASSWORD`) lists all 7 instances. 📸 `0-eureka.png`

## 1. Frontend → gateway → services

Open http://localhost:5173/status. The page calls `GET <base>/ping` on every service through the gateway.

**Expected:** 5 rows **UP**, each with an instance port and a trace ID. Click **Check again** a few times: `booking-payment-service` alternates between ports 8083 and 8093. 📸 `1-status-page.png`

## 2. Internal event: one publish, two services

In Kafka UI (http://localhost:8090) → **squad-broker** → **Topics** → `pp.room.events.v1` → **Produce Message**:

- **Key:** `smoke-room-1`
- **Value** (change `timestamp` to now if you like; any valid time works):

  ```json
  {"messageId":"8f0c2a1e-1b2c-4d3e-8f40-000000000001","correlationId":"8f0c2a1e-1b2c-4d3e-8f40-000000000002","traceId":"8f0c2a1e-1b2c-4d3e-8f40-000000000003","type":"ROOM_CREATED","schemaVersion":"1.0","source":"PP","timestamp":"2026-12-08T00:00:00.000Z","payload":{"roomId":"smoke-room-1","branchId":"smoke-branch-1"}}
  ```

**Expected:**

- `Received ROOM_CREATED for room smoke-room-1` appears **once in pricing** and **once in booking**, in only one of the two booking terminals. 📸 `2-booking-log.png`, `2-pricing-log.png`
- Kafka UI → **Consumers**: `pp-booking-service` has 2 members sharing the 6 partitions; `pp-booking-service` and `pp-pricing-service` both have lag 0. 📸 `2-consumer-groups.png`

## 3. Contract check: answer a CP search request

Kafka UI → topic `rs.search.request.v1` → **Produce Message**:

- **Key:** `c0ffee00-0000-4000-8000-000000000001`
- **Value** (the contract's `searchProviders` example with a `deadline` in the future; a request past its deadline is skipped):

  ```json
  {"messageId":"e1a2b3c4-0000-4000-8000-000000000001","correlationId":"c0ffee00-0000-4000-8000-000000000001","traceId":"7ace0000-0000-4000-8000-000000000001","type":"SEARCH_PROVIDERS","schemaVersion":"1.0","source":"CP","replyTo":"rs.search.response.v1","attempt":1,"deadline":"2030-01-01T00:00:00.000Z","timestamp":"2026-12-08T00:00:00.000Z","payload":{"city":"Hoi An","country":"VN","q":"Single Bed Free WiFi Homestay","limit":10}}
  ```

Open topic `rs.search.response.v1` → **Messages**.

**Expected:** one message with `"type":"SEARCH_PROVIDERS_RESULT"`, `"status":"OK"`, `"source":"PP"`, the **same** `correlationId` (`c0ffee00-…0001`), `causationId` = the request's `messageId` (`e1a2b3c4-…0001`), and payload `{"items":[],"pageInfo":{"limit":10,"hasMore":false},"appliedFilters":{…}}`. The list is empty because the catalogue has no data yet. 📸 `3-search-response.png`

## 4. DLQ: a broken message does not block the topic

1. Produce to `rs.search.request.v1` with key `c0ffee00-0000-4000-8000-000000000002` and this value (deliberately not JSON):

   ```text
   {"this is": not json
   ```

2. Produce the step 3 message again with the **same key** `c0ffee00-0000-4000-8000-000000000002`, and with every `…0001` at the end of `messageId`, `correlationId` and `traceId` changed to `…0002`. The same key puts both messages on the same partition, right after each other.

**Expected:**

- Topic `rs.search.request.v1.dlq` has one message with key `c0ffee00-…0002`: `originalEnvelope` (the broken text), `errorReason` (`malformed envelope JSON …`) and `failedAt`. 📸 `4-dlq.png`
- `rs.search.response.v1` also has the answer for `c0ffee00-…0002`. The broken message was on the same partition just before it, so a bad message does not block the partition. 📸 `4-next-request-answered.png`
- Consumer group `pp-search-service` has lag 0.

## Feature walkthroughs

- [Provider sign-in lockout](provider-lockout.md)
- [Provider session issuance, refresh, and logout](provider-sessions.md)

## If something fails

| Symptom | Likely cause |
|---|---|
| Status page: every row "Gateway not reachable" | Gateway not running, or `VITE_API_BASE_URL` points elsewhere |
| A row shows `503 SERVICE_UNAVAILABLE` | That service is not running or not yet in Eureka (wait 30 s) |
| No reply on `rs.search.response.v1` | `deadline` in the past, or catalogue-search-service not running. Its log shows why. |
| The message went to the DLQ instead | The log line `Sending … to rs.search.request.v1.dlq: …` gives the reason, e.g. a missing field |
