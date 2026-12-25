# Provider password reset (#328)

The backend reset API is off by default. Set `ACCOUNT_PASSWORD_RESET_ENABLED=true` on account-service only in an isolated test environment. Use the configured activation frontend origin for reset links. Before enabling reset in a shared environment, build the browser screens and agree what happens to existing sessions when the password changes. Reset does not currently revoke those sessions.

To run the focused checks from `backend/` with JDK 21 and Docker:

```sh
./mvnw -pl account-service,api-gateway -am \
  -Dtest=PasswordResetMailDeliveryTest,RegistrationValidatorTest -Dsurefire.failIfNoSpecifiedTests=false \
  -Dit.test=PasswordResetRepositoryIT,RegistrationServiceIT,GatewayAuthIT -Dfailsafe.failIfNoSpecifiedTests=false verify
```

## API through the gateway

| Route | JSON body | Response |
|---|---|---|
| `POST /auth/password-reset/request` | `{ "email": "…" }` | `202`, empty body. It does not confirm eligibility or mail delivery. |
| `POST /auth/password-reset/confirm` | `{ "shardNo": 0, "token": "…", "password": "…", "repeatPassword": "…" }` | `200` with `status: PASSWORD_CHANGED` or `PASSWORD_CHANGED_UNLOCK_UNCONFIRMED`. Invalid links and invalid passwords return `400`. No response issues a session. |

The routes accept JSON bodies up to 16 KiB. The gateway allows 5 requests and 10 confirmations per source IP in separate 60-second windows. It returns `429` with `Retry-After` at the limit, or `503` if Cache Redis cannot enforce the limit. Keep account-service behind the gateway. The application also uses separate bounded queues for account lookup and SMTP, plus a per-account mail cooldown.

## Behavior to verify

- A request normalizes the email and uses the recorded shard. Only activated local accounts with an existing password qualify. Pending and Google-only accounts cannot acquire local credentials. A one-minute per-account delivery cooldown does not invalidate a previous link. The endpoint responds before lookup or SMTP and returns the same response when a queue is full.
- The 30-minute reset link uses a distinct token format and a separate table. Store the digest only. Put the credential in the HTTPS landing page's fragment (`/auth/reset-password#shard=…&token=…`), not a query string. The browser should remove the fragment promptly and avoid recording the link in logs, analytics or screenshots. Loopback HTTP is for development only.
- Confirmation applies the shared local password policy. The repository checks expiry under the account lock and commits the replacement password and ticket consumption together. Other outstanding links for that account are invalidated by the same commit. Rejecting or replaying a link must not trigger Redis cleanup or issue a session.
- After PostgreSQL commits, the cleanup adapter calls #257's `AccountLockout.clearAfterPasswordReset(providerId)`. The integration test uses the deployment Redis ACL to check lock and failure-window cleanup, and checks that Redis refusing the delete leaves the new password committed. If Redis does not confirm cleanup, show a distinct outcome: **the password changed, but sign-in may stay locked until natural expiry**. Do not ask the user to resubmit that consumed link and do not blindly replay the Redis operation, since it could erase newer attempts. If access is still needed after the wait, the provider can request a new link. Decide whether and how #190 invalidates sessions issued before the password change before enabling the feature.

Once the browser screens and session policy are ready, verify delivery through the actual mail provider. Test old and new passwords using both identifiers, natural expiry, and a simulated Redis cleanup failure on staging and on the target deployment. Do not publish fixture credentials or count local Testcontainers as deployed evidence.
