# Tomato Live backend

Status: work in progress. **The Spring Boot and Maven parts have never been built or run.**

## What exists
| Area | State |
|---|---|
| Maven parent, `common`, nine service modules, `application.yml` | Written, XML/YAML parse only |
| Dockerfiles, `docker-compose.yml` | Written, never run |
| Order state machine (`order-service`) | Tested with javac + JUnit |
| Webhook HMAC and timestamp check (`payment-service`) | Tested; no HTTP endpoint or replay storage yet |
| Offer acceptance, capacity, assignment, expiry, event dedup, outbox insert (`dispatch-service`) | Tested on MySQL 8.0.46 via plain JDBC; not wired to Spring |

There are no REST APIs, authentication, Kafka, Redis logic, SSE, support engine,
simulator or observability configuration yet.

## Test the core (JDK 21, no Maven)
    JUNIT_JAR=/path/junit-platform-console-standalone.jar \
    JDBC_JAR=/path/mariadb-java-client.jar \
    DISPATCH_JDBC_URL='jdbc:mariadb://127.0.0.1:3306/d?user=U&password=P' \
    bash scripts/verify-core.sh

The schema must be empty. Without `DISPATCH_JDBC_URL` the database tests are not run.

## Build and start (not yet verified; needs Maven Central and Docker)
    mvn verify
    cp .env.example .env   # replace change-me values
    docker compose up --build

## Roadmap
1. Build Phase 1 with Maven and Compose; fix what fails.
2. Auth, gateway, JWT, common error handling, OpenAPI.
3. Orders and idempotency. 4. Webhook endpoint and replay storage.
5. Rider and Redis GEO. 6. Dispatch over Kafka, retries, outbox relay, capacity release.
7. Tracking. 8. Restaurant and evaluator hooks. 9. Support.
10. Observability, simulator, Testcontainers, load test, full documentation.

## Open points
- The webhook body has no currency field, although currency verification is required.
  Proposal: store currency on the payment intent and verify `data.currency` when present.
- Spring Boot 3.5.16 is the last free 3.x release (OSS support ended June 2026).
  Consider Spring Boot 4 if the 3.x requirement is negotiable.
# tomato-live
