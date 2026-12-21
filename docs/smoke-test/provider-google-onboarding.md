# Google provider onboarding (#187)

This checkpoint has an internal identity verifier and onboarding persistence. It does **not** expose a Google callback, accept a browser ID token, or issue an application session.

From `backend/` with JDK 21 and Docker:

```sh
./mvnw -pl account-service -am \
  -Dtest=GoogleIdentityVerifierTest,RegistrationValidatorTest -Dsurefire.failIfNoSpecifiedTests=false \
  -Dit.test=GoogleOnboardingIT,RegistrationServiceIT -Dfailsafe.failIfNoSpecifiedTests=false verify
```

The verifier checks Google's signature, accepted issuers, configured client ID, timestamps, verified email, and the nonce supplied by the server's authorization attempt. The stable Google `sub` identifies the provider. Email is used for shard placement and collision checks, never to auto-link an existing local account. The Google address is not subject to the narrower local signup pattern. Returning Google subjects use their recorded shard without scanning for an email.

New users provide only phone, residence, company, and address. The pending result contains the verified email, missing field names and an opaque 15-minute ticket. The database stores just the ticket digest. Completing onboarding consumes the ticket, reserves the identifiers and creates one active, passwordless profile in one transaction. A conflict rolls back the account and the ticket consumption. Never record tickets, codes, or tokens in logs or evidence.

Before exposing routes, agree the frontend/server contract with #188/#191. The current browser flow does not supply a server-owned authorization attempt. Introduce a short-lived, browser-bound, single-use attempt with state, nonce and PKCE; exchange the code server-side against the configured redirect URI. Call #190's session handoff only after verifying and resolving the Google subject. Verify new, returning, expired and mismatched attempts with configured Google test credentials and the actual browser on staging and the target deployment.
