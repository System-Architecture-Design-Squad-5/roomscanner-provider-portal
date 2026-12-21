# Provider sign-in lockout

## Policy and deployment

Auth Redis stores lockout state by provider ID, so email and phone share the same counter. Five failed password checks in a rolling 60-second window lock the provider for 15 minutes. Attempts while locked do not extend the lock. Redis supplies the clock and applies the update atomically.

- Deploy the updated Auth Redis ACL template and restart Redis to apply the account service's `TIME` permission. Keep Auth Redis private and do not configure eviction of lockout keys.
- Redis replays the append-only file with the default user's permissions. That user has replay permissions but is disabled and has no password. Do not enable it. The Compose health check authenticates as `account-service`.
- Sign-in must deny access if it cannot check the lock or record a failure. A supported password reset clears the same lock and failure window **after** the new password commits. If Redis cleanup cannot be confirmed, do not report that the account was unlocked. The lockout policy provides the clear operation; [#328](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/328) owns the password-reset flow.

## Local verification

From `backend/`, with JDK 21 and Docker:

```sh
./mvnw -pl account-service -am verify
```

- `AccountLockoutIT` uses the deployment ACL and independent Redis clients to check the threshold, account isolation, concurrency, and expiry. It verifies that the gateway's Auth Redis user cannot read lockout state. One test checks the full 15-minute TTL; another shortens a separate lock to exercise expiry.
- `AuthRedisPersistenceIT` verifies that a restart preserves pending failures and active locks and that unauthenticated connections are refused.

These tests are not staging or target Docker deployment evidence.

## Staging and target Docker verification

After [#189](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/189) integrates the policy into deployed sign-in, repeat these checks in **both** environments with disposable accounts:

1. Alternate five wrong passwords across the same provider's email and phone within 60 seconds. Confirm that the fifth locks that provider and an unrelated provider is unaffected.
2. Check that correct credentials are denied through both identifiers across available instances. Confirm that denied attempts do not extend the lock and that both identifiers work after natural expiry.
3. Once #328 provides the supported reset flow, verify separately that a successful reset clears a new lock without an administrative Redis edit.
4. Record the deployed revision and redacted results on [#257](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/257).
