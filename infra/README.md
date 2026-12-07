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
