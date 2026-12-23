# infra: local infrastructure

Everything the services need locally, in Docker. In production these run on Machines 1–5 (see the squad system design diagram).

## Run

From the repo root:

```bash
cp .env.example .env     # first time: replace every "change-me" (letters and digits only)

docker compose --env-file .env -f infra/docker-compose.yml up -d              # start
docker compose --env-file .env -f infra/docker-compose.yml --profile pms up -d  # + local Shared PMS broker
docker compose --env-file .env -f infra/docker-compose.yml ps                 # status
docker compose --env-file .env -f infra/docker-compose.yml down               # stop, keep data
docker compose --env-file .env -f infra/docker-compose.yml --profile pms down -v  # stop and delete all data
```

## Run everything in Docker (profile `apps`)

The `apps` profile also builds and starts every backend service and the frontend, so you can run the whole portal without IntelliJ or npm:

```bash
docker compose --env-file .env -f infra/docker-compose.yml --profile apps up -d --build   # build and start
docker compose --env-file .env -f infra/docker-compose.yml --profile apps ps              # wait until all are "healthy"
docker compose --env-file .env -f infra/docker-compose.yml --profile apps logs -f catalogue-search-service
docker compose --env-file .env -f infra/docker-compose.yml --profile apps down            # stop, keep data
```

| Open | URL |
|---|---|
| Frontend | http://localhost:5173 |
| API gateway | http://localhost:8080 |
| Eureka dashboard (`EUREKA_USER` / `EUREKA_PASSWORD`) | http://localhost:8761 |

- **Stop the same services in IntelliJ first.** The gateway, Eureka and the frontend use the same host ports (8080, 8761, 5173). Change `GATEWAY_PORT`, `EUREKA_PORT` or `FRONTEND_PORT` in `.env` if you need both.
- **The first build takes a few minutes** (Maven and npm downloads). Later builds reuse the download cache.
- **Only the gateway, Eureka and the frontend have host ports.** The services are reached through the gateway, as in production. `booking-payment-service` runs as two containers.
- **Enable local provider sessions explicitly.** Set `ACCOUNT_SESSIONS_ENABLED=true`, `GATEWAY_AUTH_ENABLED=true`, a shared `JWE_ENCRYPTION_KEY`, and the approved `GATEWAY_ALLOWED_ORIGINS` in `.env`. Compose passes the same key and origins to account-service and the gateway. See the [session runbook](../docs/smoke-test/provider-sessions.md) for the HTTPS and cookie requirements.
- **No secrets in the images.** Every password comes from `.env` when a container starts, and each container gets only its own. The frontend's `VITE_*` values are built into the JavaScript, so they must never be secrets.
- **Rebuilds give the same result.** Base images, Maven (`mvnw`) and npm packages (`package-lock.json`) are pinned.
- **Build a single image:**

  ```bash
  docker build -f backend/catalogue-search-service/Dockerfile -t pp/catalogue-search-service backend
  docker build -t pp/frontend frontend
  ```

Ports clash with something else on your machine (another Redis or Kafka)? Change the host ports in `.env`: `POSTGRES_PORT`, `AUTH_REDIS_PORT`, `CACHE_REDIS_PORT`, `KAFKA_PORT`, `PMS_KAFKA_PORT`, `KAFKA_UI_PORT`, `S3_PORT`, `MAILPIT_*_PORT`. Then update the matching client settings (`KAFKA_BOOTSTRAP_SERVERS`, `*_DB_URL`).

The Postgres init script runs only when the volume is empty. If you change DB passwords in `.env`, run `down -v` and start again.

## Containers

| Service | Host port | Stands in for | Notes |
|---|---|---|---|
| `postgres` | 5432 | 6 PostgreSQL 16 databases | `init/01-init-databases.sh` |
| `auth-redis` | 6379 | Auth Redis | ACL users: `account-service`, `api-gateway` |
| `cache-redis` | 6380 | Cache Redis | One ACL user per service. Expired-key events on (`Ex`). |
| `kafka` | 9092 | Squad Kafka broker (Machine 4) | KRaft, PLAINTEXT, auto-create off. Containers use `kafka:29092`. |
| `kafka-init` | — | — | Creates topics, then exits |
| `kafka-ui` | 8090 | — | Browse topics and messages |
| `image-storage` | 9000 | Image Storage / CDN | Adobe S3Mock: S3 API, bucket `pp-images` created at start, objects readable at `http://localhost:9000/pp-images/<key>`. In memory: data is lost on restart. |
| `mailpit` | 1025 (SMTP), 8025 (UI) | Email Provider | Activation emails show up in the UI |
| `pms-kafka` *(profile `pms`)* | 9094 | Shared PMS broker (Machine 5) | Containers use `pms-kafka:29094` |
| 8 backend services *(profile `apps`)* | 8761 (Eureka), 8080 (gateway) | Machines 1–4 | Built from `backend/<service>/Dockerfile`. Other services have no host port. |
| `frontend` *(profile `apps`)* | 5173 | Frontend host | nginx serving the Vite build, from `frontend/Dockerfile` |

Why not MinIO: MinIO no longer publishes community Docker images (`minio/minio` and `minio/mc` can't be pulled). The services use the AWS S3 SDK, so any S3-compatible server works. Only `S3_ENDPOINT` changes. Configure the S3 client with **path-style access** (`forcePathStyle(true)`), because the mock has no per-bucket DNS names.

## PostgreSQL

| Database | User | Schemas |
|---|---|---|
| `account_db` | `account_svc` | `shard_0`, `shard_1`, `global` |
| `catalogue_db` | `catalogue_svc` | `shard_vn`, `shard_sg`, `global` |
| `booking_db` | `booking_svc` | `shard_vn`, `shard_sg`, `global` |
| `pricing_db` | `pricing_svc` | `public` |
| `event_db` | `event_svc` | `public` |
| `pms_db` | `pms_svc` | `public` |

Each user owns only its own database. `CONNECT` is revoked from `PUBLIC`. Tables are created by each service's Flyway migrations, not here.

```bash
psql "postgresql://booking_svc:<password>@localhost:5432/booking_db" -c '\dn'
```

## Redis ACL

`redis/*.acl.template` lists the users and their key prefixes. `redis/render-acl.sh` fills in passwords from `.env` when the container starts, so no password is committed.

| Instance | User | Key prefixes |
|---|---|---|
| auth-redis | `account-service` | `revoked:`, `refresh:`, `lockout:`, `shard:` |
| auth-redis | `api-gateway` | `revoked:` (read-only) |
| cache-redis | `api-gateway` | `request_rate_limiter.` (sorted sets: sliding-window rate limit) |
| cache-redis | `catalogue-search-service` | `search:`, `geo:`, `rating:`, `pending:`, `processed:` |
| cache-redis | `booking-payment-service` | `idem:`, `hold:`, `quote:`, `pending:`, `processed:` + `__keyevent@*__:expired` |
| cache-redis | `pricing-discount-service` | `pricing:`, `processed:` |
| cache-redis | `event-notification-service` | `event:`, `pending:`, `processed:` |
| cache-redis | `pms-subscription-service` | `pms:`, `pending:`, `processed:` |
| both | `admin` | everything (local debugging) |
| both | `default` | `PING` only (healthcheck) |

`pending:` and `processed:` are shared because the contract fixes their format (`pending:{source}:{type}:{correlationId}`).

`notify-keyspace-events` is set by the server. Services can't run `CONFIG`, so in Spring set the keyspace-notification config parameter to empty (`keyspaceNotificationsConfigParameter = ""`). Otherwise Spring tries `CONFIG SET` and fails.

```bash
redis-cli -p 6380 --user booking-payment-service --pass <password> SET hold:test 1   # OK
redis-cli -p 6380 --user booking-payment-service --pass <password> SET search:test 1 # NOPERM
```

## Kafka topics

`kafka/create-topics.sh`: 6 partitions, replication factor 1, 7-day retention, and a `.dlq` per topic with 14-day retention (contract `04-kafka.md` §2).

| `--scope` | Where | Topics |
|---|---|---|
| `all` (default) | local | 11 `rs.*` (including CP-owned, so we can develop without CP) + 13 `pp.*`, each with a `.dlq` = 48 |
| `pp-owned` | Machine 4 | 5 PP-owned `rs.*` + 13 `pp.*`, each with a `.dlq` = 36 |
| `pms` | PMS broker | 6 `pms.5.pp.*`, each with a `.dlq` = 12 |

In production, pass `KAFKA_COMMAND_CONFIG=/path/client.properties` with the SASL_SSL / SCRAM-SHA-512 settings for `pp-svc`.

```bash
docker compose --env-file .env -f infra/docker-compose.yml exec kafka \
  /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:29092 --list
```
