# Provider login verification

## Routing and authentication

Login uses recorded placement, not a new placement calculation. Auth Redis caches only the provider ID and shard under `shard:email:<normalized-email>` or `shard:phone:<normalized-phone>` for five minutes. On a miss, login looks up the global directory and queries only the recorded shard. The selected row must still match the canonical identifier; stale entries are rejected, not used to try another shard. If a future change moves an account or changes an identifier, evict the affected keys after the database transaction commits.

Only an activated local account can obtain a principal. Lockout uses the provider ID and must be confirmed by Auth Redis; a route-cache miss or failure does not bypass that check.

## Local service checks

With the [#257](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/257) policy present, run from `backend/` with JDK 21 and Docker:

```sh
./mvnw -pl account-service -am verify
```

| Test | Evidence |
| --- | --- |
| `LocalLoginIT` | With PostgreSQL and Auth Redis, both identifiers use the recorded shard. A disposable provider is denied through both identifiers while pending and returns the same principal through both after activation. The tests exercise both shards, route cache misses and hits, stale routes, Google-only accounts, mixed failures, and authentication after lock expiry. |
| `LoginRoutingTest` and `LocalAuthenticationTest` | An unknown identifier does not query a shard; a warm route does not read the directory. A stale route is rejected without a shard scan. A lock or unavailable lockout state prevents authentication, including when a lock is reached during password verification. Exhausted password-work capacity is not a failed password attempt. |
| `AccountLockoutIT` and `AuthRedisPersistenceIT` | The [shared lockout tests](provider-lockout.md) cover the threshold, independent Redis clients, the real TTL, expiry, and restart. A shortened TTL in local tests exercises expiration; it is not a deployed 15-minute walkthrough. |

These checks verify the internal authentication service. They do not exercise a public login response or issue sessions. Internal rejection reasons are not an HTTP contract.

## Staging and target Docker

Repeat this walkthrough in both environments once [#190](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/190) connects local authentication to the public session endpoint:

1. Create a disposable provider using the [registration walkthrough](provider-registration.md). Try email and international phone before activation; neither may issue a session. Activate the account and sign in with both identifiers. Verify the same provider identity through an authenticated response. Include a provider on each shard.
2. For the disposable account only, evict its Auth Redis routing entries (`shard:email:<normalized-email>` and `shard:phone:<normalized-phone>`) with the existing Redis admin access. Sign in once with each identifier and check that its entry is refilled with the recorded provider and shard and a bounded TTL. Repeat with warm entries. Use restricted test telemetry to verify that login never queries unrelated shards.
3. Follow the [lockout walkthrough](provider-lockout.md) to verify mixed-identifier failures and natural recovery. Link the threshold and recovery results from [#257](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/257); password-reset recovery is tracked separately in [#328](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/328).
4. Record the revision, environment and redacted results in [#189](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/189). Attach the same-account pre/post-activation result to [#186](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/186). Do not include passwords, activation tokens, session credentials, or unredacted routing keys.
