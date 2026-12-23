# Verify gateway policy (#222)

From `backend/`, with JDK 21 and Docker:

```sh
./mvnw -pl api-gateway -am -Dit.test=GatewayRoutingIT,GatewayAuthIT -Dfailsafe.failIfNoSpecifiedTests=false verify
```

The tests use a real gateway and Redis with a controlled discovery client and service. They check a discovered REST route, `429` with `Retry-After`, controlled `503` when the route has no instance, and the login breaker. The recovery test uses the configured 30-second open interval rather than shortening it: a recovered destination is not called while open, the first two successful probes leave the breaker half-open, and the third closes it. Allow at least 30 extra seconds for this test. This is local policy verification with a fixture backend, not real account authentication, Eureka or target deployment evidence.

| Policy | Required behavior |
| --- | --- |
| Authenticated rate limit | 100 requests / 60 seconds per provider across protected routes. Exhausting one provider's quota does not affect another provider. |
| Anonymous sign-in/registration | 20 requests / 60 seconds per client IP, shared by `/auth/login` and `/auth/register`. |
| Login circuit breaker | 10 calls, 50% failure rate, 30-second open interval, 3 half-open probes. A wrong-password `401` does not count as a service failure. |

For real Eureka registration, follow [#251's registration checks](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/251). For real login routing and recovery after probes, use [#261](https://github.com/System-Architecture-Design-Squad-5/roomscanner-provider-portal/issues/261) once the login endpoint is available in the deployment. Record the build revision and link reviewer, staging and target results separately.
