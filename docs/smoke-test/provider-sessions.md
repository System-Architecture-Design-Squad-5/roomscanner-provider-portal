# Provider session verification

## API and deployment contract

Enable `ACCOUNT_SESSIONS_ENABLED` on account-service and `GATEWAY_AUTH_ENABLED` on the gateway only in an environment that serves them with the same configured `JWE_ENCRYPTION_KEY`. Use the team's HTTPS frontend and API addresses, and set `GATEWAY_ALLOWED_ORIGINS` to their approved frontend origins. Keep both Redis instances private and apply the Auth Redis ACL and persistence guidance in [provider lockout](provider-lockout.md). The session write and access-token revocation run together on the existing standalone Auth Redis; the script is not a Redis Cluster deployment contract.

| Request | Success | Rejection |
| --- | --- | --- |
| `POST /auth/login`, JSON `{ "identifier": "…", "password": "…" }` | `200`, `{ "accessToken": "…" }` and a refresh cookie | Invalid credentials, inactive accounts and locked accounts all return the same `401`; dependency unavailability returns `503`. |
| `POST /auth/refresh`, current refresh cookie | `200`, a new access token and replacement refresh cookie. The prior access token is revoked through its expiry. | An absent, expired or already rotated cookie returns `401` and no new credential. |
| `POST /auth/logout`, current refresh cookie | `204`; ends the refresh session, expires the cookie, and revokes its access token through expiry. It works even if the access token already expired. | An invalid or stale cookie returns `401`, not a successful logout; unavailable storage returns `503`. |

These POSTs require one exact allowed `Origin`. Successful responses are not cacheable. The refresh cookie is host-only, `Secure`, `HttpOnly`, `SameSite=Lax`, scoped to `/auth`, and lasts seven days. Each successful rotation starts a new seven-day refresh lifetime. The browser keeps the 15-minute access token in memory and uses it as a bearer on protected calls. For browser deployments, keep the frontend and gateway same-site and send credentialed requests; do not disable the cookie protections to accommodate a cross-site deployment. Serialize refresh and logout in the client: if a refresh succeeds first, use its replacement cookie for logout. An unsuccessful logout must not be reported as server-side revocation.

The access token contains the application provider ID, server-assigned `PROVIDER` role, token ID, issue time and expiry. For Google, [#187](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/187) must verify Google and finish local onboarding before calling the session handoff. That handoff also includes the verified Google subject; it is not a Google callback or proof of completed onboarding.

## Automated checks

From `backend/` with JDK 21 and Docker:

```sh
./mvnw -pl account-service,api-gateway -am verify
```

- `AccessTokenIssuerTest` checks the JWE claims and 15-minute lifetime. `SessionConfigurationTest` checks that issuance defaults off and an enabled issuer requires a valid key.
- `SessionLifecycleIT` uses PostgreSQL and Auth Redis under the deployment ACL. It checks local sign-in before and after activation, lockout rejection, cookie attributes, refresh and logout, replay, expiry, origin enforcement, and concurrent rotation/logout. It also exercises the Google session handoff with a controlled verified-identity fixture, not against Google.
- `GatewayAuthIT` checks protected-route denial for expired and revoked tokens, controlled failure on unavailable revocation state, and routing of cookie-authenticated session endpoints.

## Check a real gateway

With the gateway and account-service running and a disposable local provider already activated, run from the repo root:

```sh
python3 docs/smoke-test/tools/provider-sessions.py \
  --gateway http://localhost:8080 --origin http://localhost:5173 \
  --email disposable-provider@example.com --phone +6501234567
```

The probe prompts for the disposable password. Use the deployed HTTPS origins when checking staging or the target deployment. HTTP is only accepted on loopback. The probe checks that email and phone reach the same provider on `/accounts/ping`, then checks that refresh and logout revoke access and reject the old refresh cookie. It prints only pass/fail, not provider IDs or credentials. It checks the cookie attributes and sends the cookie directly, so still verify browser storage, the real Google path, and independent access-token expiry separately.

## Browser integration handoff (#191/#192)

The frontend from PR #334 already sends `{identifier,password}`, uses `credentials: include`, and keeps its access token in memory. It also requires `GET /accounts/me` after login and silent refresh; if that read fails, the UI clears the token and treats the session as failed. Coordinate that minimal authenticated read with #192 before counting a browser sign-in walkthrough as passing. A `200` from `/auth/login` alone is not enough.

The current browser has a special `429 ACCOUNT_LOCKED` display, but this backend deliberately gives locked, inactive and wrong-password accounts the same `401`. The browser can still distinguish service failures (`503`) and perimeter throttling (`429`) without exposing a provider's lock status. Verify the intended UI messages with #191 rather than changing the backend to disclose account state.

For #328, a successful password change and Redis lock cleanup are not the same as revoking existing sessions. This branch revokes the current token on refresh or logout; it does not yet provide a per-provider revocation operation that reset can call. Do not claim reset invalidates existing sessions until that policy and its backend enforcement are implemented and tested.

## Staging and target Docker walkthrough

1. Activate a disposable provider using the [registration walkthrough](provider-registration.md). Before activation, both identifiers must be denied; afterward, both must produce the same application ID on a protected path. Link the same-provider result to #186 and #189.
2. Inspect each access token only in an authorized test environment with a test key. Record the claim names, role, and 15-minute lifetime (do not save credentials or the key). Confirm the refresh cookie's attributes and seven-day lifetime in the browser and that the access token is not stored persistently.
3. Refresh once. Check that both credentials rotate, an old refresh cookie produces no credentials, and the prior access token is rejected. Log out with the current cookie, then verify its access token cannot reach a protected route or refresh. Independently verify expiry with a separate access token. Record redacted evidence of the revocation marker's TTL rather than copying a token or its identifier.
4. When #187 is available, repeat for a real Google sign-in and verify the Google-derived claim, role, and same application identity. An incomplete or failed Google sign-in must not issue a session.
5. Record the revision, environment, redacted results and review resolution on [#190](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/190). Local Docker and controlled Google handoff tests do not replace these checks.
