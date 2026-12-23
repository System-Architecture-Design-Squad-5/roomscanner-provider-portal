# Google provider onboarding (#187)

This checkpoint has internal authorization-code exchange, identity verification, and onboarding persistence. It does **not** expose a Google callback, accept a browser ID token, or issue an application session.

From `backend/` with JDK 21 and Docker:

```sh
./mvnw -pl account-service -am \
  -Dtest=GoogleAuthorizationFlowTest,GoogleIdentityVerifierTest,RegistrationValidatorTest -Dsurefire.failIfNoSpecifiedTests=false \
  -Dit.test=GoogleOnboardingIT,RegistrationServiceIT -Dfailsafe.failIfNoSpecifiedTests=false verify
```

The verifier checks Google's signature, accepted issuers, configured client ID, timestamps, verified email, and the nonce supplied by the server's authorization attempt. The stable Google `sub` identifies the provider. Email is used for shard placement and collision checks, never to auto-link an existing local account. The Google address is not subject to the narrower local signup pattern. Returning Google subjects use their recorded shard without scanning for an email.

New users provide only phone, residence, company, and address. The pending result contains the verified email, missing field names and an opaque 15-minute ticket. The database stores just the ticket digest. Completing onboarding consumes the ticket, reserves the identifiers and creates one active, passwordless profile in one transaction. A conflict rolls back the account and the ticket consumption. Never record tickets, codes, or tokens in logs or evidence.

The internal coordinator creates a ten-minute, browser-bound attempt with state, nonce and S256 PKCE. It stores state and browser-binding digests, and keeps the nonce and PKCE verifier server-side. A callback consumes the attempt before sending the code to Google's fixed token endpoint with the configured redirect URI; replay and browser mismatches do not reach Google. An unavailable token exchange requires starting a new attempt. The local tests use mock HTTP exchange and signed verifier fixtures, not Google's live service.

Before exposing routes, agree the new start/callback contract with #188/#191. The existing browser flow creates only client-side state. A server adapter must rate-limit attempt creation, set the binding in a short-lived host-only `Secure`, `HttpOnly`, `SameSite=Lax` cookie and clear it after completion; never put the binding in a redirect or response body. Accept the code and state from the approved frontend, not a user-selected redirect URI, and call #190's session handoff only after verification and local onboarding. Verify new, returning, expired and mismatched attempts with configured Google test credentials and the actual browser on staging and the target deployment.
