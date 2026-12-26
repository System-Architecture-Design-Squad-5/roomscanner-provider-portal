# RoomScanner: Provider Portal (Team 9, Squad 5)

Provider Portal (PP) for RoomScanner. Providers (receptionists) manage branches, rooms, discounts, bookings and their PMS subscription. The Customer Portal (Team 10) talks to us only over Kafka, using the squad API contract.

- **Backend:** Spring Boot 3.5 microservices (Java 21, Maven), with Spring Cloud Gateway and Eureka
- **Frontend:** React 18 + Vite + TypeScript SPA with headless components
- **Data and messaging:** PostgreSQL 16 (one database per service, sharded schemas), Redis 7 (Auth and Cache), Apache Kafka 3.x (KRaft)

## Team

Required by `M2-D01`: each member's full name mapped to their GitHub username.

| Member | Role (project charter) | GitHub username |
|---|---|---|
| Nguyen Viet Ngan Anh | Project manager · booking and payments | `TODO` |
| Do Minh Thinh | Catalogue, search, data model | `TODO` |
| Phan Xuan Hung | Frontend | `TODO` |
| Nguyen Tri Khai | Kafka integration, squad liaison | `TODO` |
| Nguyen An Nhien | Identity, security, infrastructure | `TODO` |

## Repository layout

```
.
├── .github/        pull request template (records reviewer feedback, TW-M02)
├── backend/        Maven multi-module: common, discovery-server, api-gateway, 6 services
├── frontend/       React SPA (src/modules, src/headless, src/state, src/shared)
├── infra/          docker-compose for local Postgres, Redis, Kafka, S3 mock, Mailpit
└── docs/           milestone deliverables and architecture diagrams
```

Each folder has its own README. The architecture diagrams are in [docs/milestone-1/resources/](docs/milestone-1/resources/).

| Diagram | File |
|---|---|
| Backend containers | `PP_BE_Container.drawio` |
| Booking-payment components | `PP_BE_Component_1_Booking_Payment.drawio` |
| Catalogue-search components | `PP_BE_Component_2_Catalogue_Search.drawio` |
| Frontend containers | `PP_FE_Container.drawio` |
| Frontend booking module | `PP_FE_Component_1_Booking.drawio` |
| Headless DataTable | `PP_FE_Component_2_Headless_DataTable.drawio` |
| Data model | `PP_Datamodel.drawio` |

## Services and ports (local)

| Service | Port | Database |
|---|---|---|
| discovery-server (Eureka) | 8761 | — |
| api-gateway | 8080 | — |
| account-service | 8081 | `account_db` |
| catalogue-search-service | 8082 | `catalogue_db` |
| booking-payment-service (primary / redundant) | 8083 / 8093 | `booking_db` |
| pricing-discount-service | 8084 | `pricing_db` |
| event-notification-service | 8085 | `event_db` |
| pms-subscription-service | 8086 | `pms_db` |
| frontend (Vite dev server) | 5173 | — |

## Tool versions

| Tool | Version | Notes |
|---|---|---|
| JDK | **21** (Temurin) | Set `JAVA_HOME` to 21; newer JDKs are not tested. `./mvnw` uses `JAVA_HOME`. |
| Maven | via `backend/mvnw` (3.9.11) | No local Maven install needed |
| Spring Boot / Spring Cloud | 3.5.x / 2025.0.x | Must move together. Set in `backend/pom.xml`. |
| Node.js | 22 LTS (≥ 22.12, see `frontend/.nvmrc`) | Frontend, npm |
| Docker | Compose v2 | Local infra and Testcontainers |

## Quick start: local infrastructure

Prerequisite: Docker Desktop (or Docker Engine) with Compose v2.

```bash
cp .env.example .env              # then replace every "change-me" value
docker compose --env-file .env -f infra/docker-compose.yml up -d
docker compose --env-file .env -f infra/docker-compose.yml ps
```

| Tool | URL |
|---|---|
| Kafka UI | http://localhost:8090 |
| Mailpit (caught emails) | http://localhost:8025 |
| Image storage (S3 mock) | http://localhost:9000/pp-images/ |

See [infra/README.md](infra/README.md) for credentials, resetting data and the optional local PMS broker.

To run the whole portal in Docker (every service and the frontend, no IntelliJ or npm), add `--profile apps` and `--build`: see [Run everything in Docker](infra/README.md#run-everything-in-docker-profile-apps).

## Quick start: backend build

```bash
cd backend
./mvnw verify          # unit tests, then integration tests (*IT) in Testcontainers; needs Docker running
./mvnw test            # unit tests only, no Docker needed
```

Run the services: see [backend/README.md](backend/README.md#run-locally) (discovery-server first, then the gateway and services; the gateway answers on http://localhost:8080). It also covers conventions, the gateway rules and the shared `common` module.

## Quick start: frontend

```bash
cd frontend
npm ci                 # exact versions from package-lock.json
npm run dev            # http://localhost:5173, calls the gateway at VITE_API_BASE_URL
npm run lint && npm test && npm run build
```

The frontend reads `VITE_*` from the same repo-root `.env`. More in [frontend/README.md](frontend/README.md).

## CI

GitHub Actions ([.github/workflows/ci.yml](.github/workflows/ci.yml)) runs on every pull request and every push to `main`:

| Job | Runs when | Commands |
|---|---|---|
| Backend | `backend/**` changed | `./mvnw -B verify` on JDK 21 (unit + Testcontainers integration tests) |
| Frontend | `frontend/**` changed | `npm ci`, `lint`, `format:check`, `test`, `build` on Node 22 |
| **CI result** | always | Fails if any job above failed. **This is the only required check** in branch protection. |

A job that is not needed shows as "skipped", which counts as passed. Run the same commands locally before pushing. Failed backend runs attach the test reports as an artifact (`backend-test-reports`).

## Local vs production

| Concern | Local | Production (Machines 1–5) |
|---|---|---|
| Kafka security | `PLAINTEXT` | `SASL_SSL` + `SCRAM-SHA-512` + topic ACLs (principal `pp-svc`) |
| Kafka topics | The script creates every topic, including CP's | PP creates only the topics it owns |
| Images | S3 mock, bucket `pp-images` | S3-compatible storage + CDN |
| Email | Mailpit | Transactional email API |
| Payments | Stripe Connect sandbox (escrow only) | Stripe Connect sandbox (escrow only) |
| Shared PMS | Optional second broker (`--profile pms`) | Squad PMS broker on Machine 5 |

Only environment variables change between the two. Code does not.

## Rules

- Never commit secrets. Put real values in `.env` (gitignored). `.env.example` holds names only.
- The squad API contract is the source of truth for anything CP and PP exchange. If the contract and the M1 report disagree, the contract wins.
- Work on a branch named `type/short-description` (`feature/`, `fix/`, `chore/`, `docs/`, `refactor/`, `test/`) and open a PR into `main`.
