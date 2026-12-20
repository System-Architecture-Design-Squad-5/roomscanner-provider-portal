# Local provider registration and activation

This checks the backend flow through the gateway and a real SMTP delivery to Mailpit. The activation screen (#188) and password sign-in (#189) are separate; paste the link's fragment values into the confirmation request below. The browser-to-mailbox check is tracked in #256.

## Start the stack

With JDK 21, Docker Compose, and a repo-root `.env` copied from `.env.example` and filled in, run from the repo root:

```sh
docker compose --env-file .env -f infra/docker-compose.yml up -d postgres auth-redis cache-redis mailpit
```

From `backend/`, run `./mvnw -pl account-service,api-gateway,discovery-server -am install -DskipTests` once. Then run these in separate terminals:

```sh
./mvnw -pl discovery-server spring-boot:run
./mvnw -pl account-service spring-boot:run
./mvnw -pl api-gateway spring-boot:run
```

Wait for `curl -fsS http://localhost:8080/accounts/ping` to work with gateway auth off. With gateway auth on, check Eureka for the `ACCOUNT-SERVICE` instance instead. Use the port and Mailpit URL from your own `.env` if they differ from defaults.

## Register and confirm

```sh
API=http://localhost:8080
# Pick an unused email and phone on every run.
EMAIL=activation-smoke@example.com
curl -i "$API/auth/register" -H 'Content-Type: application/json' --data @- <<JSON
{"email":"$EMAIL","phone":"+6512345678","countryOfResidence":"VN","companyName":"Room Co","address":"12 Main St","password":"Provider42!","repeatPassword":"Provider42!"}
JSON
```

1. Expect **202** and an empty body once the inactive account has been saved. Email can arrive after the response. Repeat to get **409** (`STATE_CONFLICT` with `email` in `error.details`); change the email to `broken` to get a **400** with a field error. Call port `8081` instead of `8080` to repeat the field validation checks directly against account-service.
2. Open Mailpit at <http://localhost:8025>. Find the activation email, and copy `shard` and `token` from `/auth/activate#shard=…&token=…`. Read them without putting the token into shell history (bash):

   ```bash
   read -rp 'Shard: ' SHARD
   read -rsp 'Token: ' TOKEN; printf '\n'
   confirm() {
     printf '{"shardNo":%s,"token":"%s"}' "$SHARD" "$TOKEN" |
       curl -i "$API/auth/activate/confirm" -H 'Content-Type: application/json' --data-binary @-
   }
   confirm
   confirm
   unset TOKEN SHARD
   ```

   The first confirmation returns **204**. The second returns **400**, the same result as an invalid or expired link. The token is single-use; confirmation never signs the provider in. Do not include raw tokens in logs, screenshots, or issue evidence.
3. To check expiry on a disposable local account, set its `expires_at` in the shard's `provider_activation_token` table to `now()` before confirmation. The call should return **400** and leave `activated = false` and `used_at` unset. Use `global.shard_directory` (`lookup_key = 'email:<normalized-email>'`) to find its `provider_id` and `shard_no`.
4. To check recovery, stop Mailpit, register a different unused email and phone, and expect **202**. Wait for account-service to log that the mail transport did not accept the email before restarting Mailpit. Wait **60 seconds from the last link issuance**, then call:

   ```sh
   curl -i "$API/auth/activate/resend" -H 'Content-Type: application/json' \
     --data '{"email":"your-second-email@example.com"}'
   ```

   Expect **202** and a fresh email for the pending account. Unknown and already active accounts get the same empty **202**, but no mail. An anonymous resend does not revoke an earlier unexpired link. Once any link activates the account, all its other links fail.

## API and deployment notes

- The registration and resend success responses are intentionally empty. `202` does not guarantee delivery: SMTP runs in the background with two workers and up to eight waiting sends per account-service instance. If the queue is full, delivery fails, or the service restarts before sending, request a new link after the cooldown instead of registering again. The UI should show the same response for any syntactically valid resend email.
- The frontend activation page should read `shard` and `token` from the URL fragment, remove the fragment from browser history, and send `{ "shardNo": <number>, "token": "…" }` by POST. Do not put the token in a query string, analytics, or persistent browser storage.
- Requests must be JSON bodies at most 16 KiB. All seven registration fields must be JSON strings. Passwords are capped at 256 UTF-16 code units. Gateway confirmation and resend share a 10-per-minute IP limit, separate from login/register's 20-per-minute limit. Account-service returns 429 with `Retry-After` when both password work slots are occupied.
- For staging and the target deployment, point `ACTIVATION_FRONTEND_ORIGIN` at the deployed HTTPS frontend. Use the team's actual SMTP relay with its verified `MAIL_FROM`. Configure `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, and `MAIL_SMTP_AUTH` as required. Use `MAIL_SMTP_STARTTLS=true` for required STARTTLS, or `MAIL_SMTP_SSL=true` for implicit TLS, depending on the relay. Mailpit is a local stand-in; it does not verify the deployed transport.
