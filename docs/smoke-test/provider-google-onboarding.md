# Google provider onboarding (#187)

Set `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` and `GOOGLE_REDIRECT_URI` on account-service, with `ACCOUNT_SESSIONS_ENABLED=true`. With blank or `change-me` credentials the start route answers `422` "Google sign-in is not set up in this environment."

| Request | Success |
| --- | --- |
| `POST /auth/sso/start` | `200`, `{ "authorizationUrl": "…" }` and the browser-binding cookie `__Secure-pp_google` (`HttpOnly`, `Secure`, `SameSite=Lax`, path `/auth/sso`, ten minutes) |
| `POST /auth/sso`, `{ "code": "…", "state": "…" }` | Known account: `200`, `{ "accessToken": "…" }` and the refresh cookie. New account: `200`, `{ "signUpToken": "…", "email": "…", "missingFields": […] }`. The binding cookie is cleared. |
| `POST /auth/sso/register`, `{ "signUpToken", "phone", "countryOfResidence", "companyName", "address" }` | `200`, `{ "accessToken": "…" }` and the refresh cookie: the new provider is signed in |

All three need an exact allowed `Origin`. The gateway counts them in the login limit (20 per 60 s per IP) and gives them their own circuit breaker. The backend never accepts a browser ID token or a redirect URI from the client.

From `backend/` with JDK 21 and Docker:

```sh
./mvnw -pl account-service -am \
  -Dtest=GoogleAuthorizationFlowTest,GoogleIdentityVerifierTest,RegistrationValidatorTest -Dsurefire.failIfNoSpecifiedTests=false \
  -Dit.test=GoogleSsoIT,GoogleOnboardingIT,RegistrationServiceIT -Dfailsafe.failIfNoSpecifiedTests=false verify
```

The verifier checks Google's signature, accepted issuers, configured client ID, timestamps, verified email, and the nonce supplied by the server's authorization attempt. The stable Google `sub` identifies the provider. Email is used for shard placement and collision checks, never to auto-link an existing local account. The Google address is not subject to the narrower local signup pattern. Returning Google subjects use their recorded shard without scanning for an email.

New users provide only phone, residence, company, and address. The pending result contains the verified email, missing field names and an opaque 15-minute ticket. The database stores just the ticket digest. Completing onboarding consumes the ticket, reserves the identifiers and creates one active, passwordless profile in one transaction. A conflict rolls back the account and the ticket consumption. Never record tickets, codes, or tokens in logs or evidence.

The internal coordinator creates a ten-minute, browser-bound attempt with state, nonce and S256 PKCE. It stores state and browser-binding digests, and keeps the nonce and PKCE verifier server-side. A callback consumes the attempt before sending the code to Google's fixed token endpoint with the configured redirect URI; replay and browser mismatches do not reach Google. An unavailable token exchange requires starting a new attempt. The local tests use mock HTTP exchange and signed verifier fixtures, not Google's live service.

Still to verify with real Google test credentials and a browser, on staging and the target deployment: new, returning, expired and mismatched attempts.
