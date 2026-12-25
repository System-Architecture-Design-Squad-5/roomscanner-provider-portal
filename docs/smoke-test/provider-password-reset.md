# Provider password reset (#328)

This checkpoint covers the internal request/redeem workflow and mail adapter. It does **not** expose a public reset endpoint. To verify it, run from `backend/` with JDK 21 and Docker:

```sh
./mvnw -pl account-service -am \
  -Dtest=PasswordResetMailDeliveryTest,RegistrationValidatorTest -Dsurefire.failIfNoSpecifiedTests=false \
  -Dit.test=PasswordResetRepositoryIT,RegistrationServiceIT -Dfailsafe.failIfNoSpecifiedTests=false verify
```

- A request normalizes the email and uses the recorded shard. Only activated local accounts with an existing password qualify; pending and Google-only accounts cannot acquire local credentials. A one-minute per-account delivery cooldown does not invalidate a previous link. A request returns normally regardless of eligibility or queue saturation; the future public endpoint must also enforce request limits before reaching this workflow.
- The 30-minute reset link uses a distinct token format and a separate table. Store the digest only. Put the credential in the HTTPS landing page's fragment (`/auth/reset-password#shard=…&token=…`), not a query string. The browser should remove the fragment promptly and avoid recording the link in logs, analytics or screenshots. Loopback HTTP is for development only.
- Confirmation applies the shared local password policy. The repository checks expiry under the account lock and commits the replacement password and ticket consumption together. Other outstanding links for that account are invalidated by the same commit. Rejecting or replaying a link must not trigger Redis cleanup or issue a session.
- After PostgreSQL commits, the cleanup adapter calls #257's `AccountLockout.clearAfterPasswordReset(providerId)`. The integration test uses the deployment Redis ACL to check lock and failure-window cleanup, and checks that Redis refusing the delete leaves the new password committed. If Redis does not confirm cleanup, show a distinct outcome: **the password changed, but sign-in may stay locked until natural expiry**. Do not ask the user to resubmit that consumed link and do not blindly replay the Redis operation, since it could erase newer attempts. If access is still needed after the wait, the provider can request a new link. Decide whether and how #190 invalidates sessions issued before the password change before enabling the feature.

Before enabling public traffic, wire the reset service and its cleanup adapter into a rate-limited API, add a bounded reset-only SMTP executor, and build the minimal browser screens. Verify delivery through the actual mail provider and test old/new credentials using both identifiers, natural expiry, and a simulated Redis cleanup failure on staging and on the target deployment. Do not publish fixture credentials or count local Testcontainers as deployed evidence.
