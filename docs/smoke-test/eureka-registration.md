# Verify Eureka registration (#251)

Run on an isolated local stack first, then repeat on staging and the target Docker deployment. Do not register synthetic instances into a shared production registry. Record the build revision, environment, HTTP statuses and selected service; do not record credentials.

`cd backend && ./mvnw -pl discovery-server -am -Dtest=DiscoveryServerTest -Dsurefire.failIfNoSpecifiedTests=false test` verifies Basic authentication at the actual registration endpoint and checks that rejected registrations leave no registry record.

For a repeatable **local** gateway run, package both services with JDK 21, then run the isolated probe with Docker and Python 3.9+:

```sh
(cd backend && ./mvnw -pl discovery-server,api-gateway -am -DskipTests package)
python3 docs/smoke-test/tools/eureka-registration.py
```

The probe exercises the real Eureka and gateway JARs, binds all listeners to loopback, creates disposable credentials and Redis, and prints the evidence and log directory. The gateway configuration in this local probe deliberately disables provider-token auth; it verifies Eureka registration and routing, not provider sign-in. The script does not target a remote environment.

For the equivalent controlled manual gateway check, run Eureka and the gateway with the same configured credentials. Use an isolated stack with no account-service instances, and use a reachable fixture serving `/accounts/ping` with a distinctive response for each registration. The gateway should initially return `503`. Submit each fixture as JSON to `POST /eureka/apps/ACCOUNT-SERVICE` with a unique `instanceId`, `app: ACCOUNT-SERVICE`, `vipAddress: account-service`, `status: UP`, a reachable `hostName`/`ipAddr`, `port: {"$": <port>, "@enabled": "true"}`, and `dataCenterInfo: {"@class": "com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo", "name": "MyOwn"}` inside the `instance` object. Use the configured credentials on all registry **reads**.

| Registration credentials | Registration | `GET /eureka/apps/ACCOUNT-SERVICE/{instanceId}` | `GET /accounts/ping` through gateway |
| --- | --- | --- | --- |
| None | `401` | `404` | `503` before the positive instance is added |
| Known-bad test password | `401` | `404` | `503` before the positive instance is added |
| Configured credentials | `204` | `200`, expected ID | `200` with only the positive fixture's marker, after registry refresh |

Keep the same service name across all cases so an unintended registration could become a gateway target. Stop the fixtures and discard the isolated registry after the run. A local run does not satisfy the staging or target deployment checks.
