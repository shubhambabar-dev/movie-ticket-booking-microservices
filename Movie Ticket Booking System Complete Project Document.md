# Movie Ticket Booking System: Complete Project Document

Event-driven microservices project with temporary seat locks, JWT security, and an API Gateway. This document combines your original spec with the missing points found in the design review. Items marked **(Added)** are new; items marked **(Decision)** are recommended design choices you can change.

## 1. Project overview

**Goal:** Users select seats for a show. Seats are locked for 5 minutes. Payment confirms the booking. Expired locks release the seats automatically.

**Core ideas:**

- Event-driven communication with Kafka.
- Redis TTL for temporary seat locks.
- MySQL 8 as the permanent source of truth for bookings.
- JWT (RS256) for authentication.
- API Gateway as the only external entry point.

## 2. Tech stack

- Java 17, Spring Boot, Spring Web, Spring Data JPA, Spring Kafka, Spring Security
- Spring Cloud Gateway (reactive, WebFlux) for the gateway
- MySQL 8, Redis, Kafka via Docker Compose
- Optional: Thymeleaf or React UI; Confluent Cloud, Redpanda, or Aiven for hosted Kafka
- **(Added)** Flyway (DB migrations), Resilience4j (timeouts, retries, circuit breaker), Micrometer Tracing + Zipkin, Testcontainers, Spring Boot Actuator

## 3. Services overview

| Service | Purpose |
| --- | --- |
| api-gateway | Single entry point; JWT validation; routing |
| auth-service | Registration, login, JWT issuance, JWKS |
| booking-service | Booking lifecycle and state machine |
| seat-lock-service | Temporary seat locks in Redis, expiry events |
| notification-service | Confirmation, failure, and expiry notifications |
| **(Added)** payment-service | Mock payment and payment callback |
| **(Added)** catalog-service | Movies, theaters, shows, seat layouts, prices |

## 4. High-level flow

1. User registers and logs in through auth-service and receives a JWT.
2. Client calls api-gateway with `Authorization: Bearer <token>`.
3. Gateway validates the JWT and routes to booking-service.
4. booking-service validates the show and seats with catalog-service, creates a booking in state `PENDING_LOCK`, and writes a `seat-lock-requested` event to the outbox.
5. seat-lock-service consumes the event, locks all seats atomically in Redis with a 5-minute TTL, and publishes `seat-lock-confirmed` or `seat-lock-failed`.
6. booking-service consumes the result: `LOCKED` (with `lock_expires_at`) or `FAILED`.
7. User pays through payment-service. On success it publishes `payment-succeeded`.
8. booking-service verifies the lock is still owned by this booking, then confirms: `CONFIRMED`. It publishes `booking-confirmed`.
9. If payment is not completed in time, the lock expires, seats are released, and `seat-lock-expired` is published. booking-service marks the booking `EXPIRED`.
10. notification-service consumes booking and expiry events and notifies the user.
11. Messages that still fail after retries go to the dead-letter topics.

**(Decision) Sync vs async locking:** The lock request is asynchronous through Kafka, as in your original design. The client gets `202 Accepted` with a booking ID and then polls `GET /bookings/{id}` (or listens over SSE) for the final state. Synchronous Feign calls are used only for reads (show validation, seat availability). If you prefer instant feedback, you can replace the Kafka lock request with a synchronous REST call to seat-lock-service; do not use both.

## 5. Service specifications

### 5.1 api-gateway

**Tasks:**

- Route requests to the correct downstream services.
- Validate the JWT on every protected request; reject invalid or expired tokens with 401.
- Forward the JWT to downstream services in the `Authorization` header.
- Optionally inject trusted headers such as `X-User-Id`, but always strip client-supplied versions to prevent spoofing.
- Keep downstream services isolated from direct external access.

**(Added):**

- Rate limiting (Redis-backed) on login and booking endpoints.
- CORS configuration for the UI origin.
- Request size limits and timeouts.
- The gateway is reactive (WebFlux), so it validates the JWT with Spring Security's reactive support. ThreadLocal does not apply in the gateway.
- Add a correlation ID (`X-Correlation-Id`) to every request if missing.

### 5.2 auth-service

**Tasks:**

- Provide the login API and verify credentials.
- Issue a signed JWT using an RS256 private key.
- Include only essential claims: user ID, roles, expiry (plus `kid` in the header).
- Expose a public key or JWKS endpoint so the gateway and services can verify tokens.
- Do not store sensitive business data in the JWT.

**(Added):**

- `POST /auth/register` with a users table (id, email, phone, password hash, roles).
- BCrypt password hashing.
- Short-lived access token (for example 15 minutes) plus refresh token endpoint.
- Logout and refresh-token revocation (store refresh tokens in Redis or the DB).
- Key rotation: publish multiple keys in JWKS identified by `kid`; consumers cache JWKS and refresh on unknown `kid`.
- `GET /users/{id}/contact` (internal) or include contact details in booking events, so notification-service knows where to send messages. Email and phone are not in the JWT.

### 5.3 booking-service

**Tasks:**

- Expose REST APIs: create booking, confirm payment (or handle the payment event).
- Store booking records in PostgreSQL.
- Request seat locks through the `seat-lock-requested` event.
- Use an idempotency key per booking request to avoid duplicate locks.
- Produce `booking-events` on booking confirmation or failure.
- When calling other services over HTTP, propagate the user's JWT using a Feign or RestTemplate interceptor.
- Validate the JWT independently as defense in depth.

**(Added):**

- Booking state machine (section 8).
- Consume `seat-lock-confirmed`, `seat-lock-failed`, `seat-lock-expired`, and `payment-succeeded`/`payment-failed`.
- Transactional outbox so DB writes and Kafka publishes cannot diverge.
- Idempotent consumers (processed-events table).
- Ownership checks: a user can only read or modify their own bookings.
- Cancel booking, booking history, and booking reference code.
- Showtime cutoff: reject bookings after the show has started.
- Expiry safety net: a scheduled job marks `LOCKED` bookings past `lock_expires_at` as `EXPIRED`, in case an expiry event is lost.
- Feign client resilience: timeouts, retries, circuit breaker.

### 5.4 seat-lock-service

**Tasks:**

- Consume `seat-lock-requested` events.
- Lock seats in Redis with a TTL (for example 5 minutes).
- Ensure only one user can lock a given seat at a time.
- Produce `seat-lock-confirmed` or `seat-lock-failed`.
- Detect expired locks and publish `seat-lock-expired` events.
- Validate the JWT on incoming HTTP calls if exposed internally.
- Use the Kafka key `showId:seatId` for ordering per seat.

**(Added) Locking details:**

- Lock all requested seats atomically (all-or-nothing) with a Lua script, or `SET NX` per seat with rollback on partial failure.
- Lock key: `lock:{showId}:{seatId}`. Value: `bookingId:userId` (owner).
- Only the owner can release or extend a lock (Lua compare-and-delete).
- Idempotency: the same `bookingId` re-requesting the same seats returns the existing lock result instead of failing.
- `GET /shows/{showId}/seat-status` returns locked seat IDs for the seat map.

**(Added) Expiry detection:** a scheduled job cannot find keys that Redis already deleted. Use a Redis ZSET `lock-expiry` with `score = expiryEpoch` and `member = showId:seatId:bookingId`. The job polls `ZRANGEBYSCORE` for due entries, checks that the lock key is really gone, publishes `seat-lock-expired`, and removes the entry. Keyspace notifications can be added as an optimization but are not reliable on their own.

### 5.5 notification-service

**Tasks:**

- Consume `booking-events` and `seat-lock-expired`.
- Send confirmation, failure, and expiry notifications through log, email, or webhook.
- Implement retry and dead-letter handling.

**(Added):**

- Idempotent sending (dedupe on `eventId`) so retries do not send duplicate emails.
- Notifications for booking failure and cancellation.
- Contact details come from the event payload or auth-service, not the JWT.

### 5.6 payment-service (Added)

- `POST /payments` creates a payment for a booking (mock gateway: always succeeds, or succeeds/fails by rule).
- Payment callback or webhook endpoint with signature or secret validation.
- Publishes `payment-succeeded` or `payment-failed` with `bookingId`, `paymentId`, and amount.
- Idempotent per `bookingId` (no double charge).
- Handles a payment that succeeds after the lock expired: publishes `payment-refund-requested`, and the booking stays `EXPIRED`.

### 5.7 catalog-service (Added)

- Owns movies, theaters, screens, seat layouts, shows, and ticket prices.
- `GET /movies`, `GET /shows?movieId=`, `GET /shows/{id}` (with seat layout and prices).
- Used by booking-service to validate that a show and its seats exist and to compute the total price.
- Read-heavy: cache with Redis.

## 6. Kafka topics

| Topic | Purpose |
| --- | --- |
| seat-lock-requested | Key = showId:seatId; ordered lock requests per seat |
| seat-lock-confirmed | Seat lock succeeded |
| seat-lock-failed | Seat lock failed |
| seat-lock-expired | Lock expired and seats released |
| booking-events | Booking confirmed, failed, expired, cancelled |
| booking-events-dlq | Failed messages after retries |
| **(Added)** payment-succeeded / payment-failed | Payment outcomes |
| **(Added)** payment-refund-requested | Refund needed (late payment, cancellation) |

**(Added) Event rules:**

- Every event has an envelope: `eventId`, `eventType`, `version`, `occurredAt`, `correlationId`, `bookingId`, `userId`, and a typed payload.
- Define schemas as versioned JSON schema or Avro.
- A booking with several seats: the lock request lists all seats; the partition key is `showId:seatId` per seat message, so use a single lock-request message per booking keyed by `showId` if you want atomic multi-seat locking, or one message per seat and aggregate results by `bookingId`. (Decision) Use one message per booking keyed by `showId` with the atomic Lua lock; per-seat ordering is then guaranteed because all locks for one show go through one partition.
- Choose partition counts deliberately (for example 6 per topic in dev) and document them.
- At-least-once delivery means every consumer must be idempotent.

## 7. Retry and DLQ

- Use Spring Kafka `@RetryableTopic` with backoff for each consumer. It creates retry topics and a DLT per consumer automatically.
- `booking-events-dlq` is the central dead-letter destination: either route the DLTs there or keep per-consumer DLTs and name them clearly.
- **(Added)** Use `ErrorHandlingDeserializer` so a bad message goes to the DLQ instead of blocking the partition (poison pill).
- **(Added)** DLQ monitoring (alert on DLQ lag) and a replay tool or endpoint.
- **(Added)** Each DLQ message keeps the original headers, error reason, and stack trace summary.

## 8. Booking state machine (Added)

```
PENDING_LOCK -> LOCKED -> CONFIRMED
     |            |
     |            +-> EXPIRED (lock TTL ended)
     |            +-> CANCELLED (user cancels before payment)
     +-> FAILED (seats unavailable)
CONFIRMED -> CANCELLED (refund flow)
```

| Transition | Triggered by |
| --- | --- |
| PENDING\_LOCK to LOCKED | `seat-lock-confirmed` |
| PENDING\_LOCK to FAILED | `seat-lock-failed` |
| LOCKED to CONFIRMED | `payment-succeeded` and lock still valid |
| LOCKED to EXPIRED | `seat-lock-expired` or expiry safety-net job |
| LOCKED to CANCELLED | User cancel request |
| CONFIRMED to CANCELLED | User cancel request (triggers refund) |

Only booking-service changes booking state. Invalid transitions are rejected and logged.

## 9. Data model (Added)

**MySQL 8 (booking-service), managed with Flyway:**

- `bookings`: id, booking\_ref, user\_id, show\_id, status, total\_amount, idempotency\_key (unique with user\_id), lock\_expires\_at, created\_at, updated\_at
- `booking_seats`: booking\_id, show\_id, seat\_id, price, status. **Unique constraint on `(show_id, seat_id)` where status is CONFIRMED** (via generated column guard in MySQL 8, final protection against double booking even if Redis fails)
- `payments` (if kept in booking-service) or in payment-service's own DB
- `outbox_events`: id, aggregate\_id, event\_type, payload, created\_at, published\_at
- `processed_events`: event\_id (primary key), consumer, processed\_at

**Redis (seat-lock-service):**

- `lock:{showId}:{seatId}` = `bookingId:userId`, TTL 300 seconds
- `lock-expiry` ZSET for expiry detection
- `idem:{idempotencyKey}` = result, TTL for idempotent replay

Each service owns its own database. Services never read another service's tables.

## 10. Security model

- **JWT:** issued by auth-service, validated by the gateway and by downstream services.
- **Gateway:** validates the token, forwards it, blocks invalid requests.
- **Service-to-service HTTP:** JWT propagated through a Feign or RestTemplate interceptor from a ThreadLocal (servlet-based services only).
- **(Added) Async paths:** ThreadLocal does not work in Kafka consumers or async threads. Put `userId` in the event envelope, so consumers do not need the user's JWT. How a consumer would authenticate its own HTTP call to another service is an open decision (section 17).
- **Defense in depth:** downstream services verify the JWT themselves and never blindly trust gateway headers.
- **Network:** only the gateway is exposed externally; downstream services are isolated (internal Docker network).
- **Keys:** RS256 asymmetric keys; the private key never leaves auth-service. Keys come from env vars or a secrets store, never from git.
- **(Added) Authorization:** role checks plus ownership checks on every booking endpoint, so booking IDs cannot be guessed to read someone else's data.
- **(Added) Hardening:** BCrypt, short token lifetime, refresh token revocation, rate limiting, CORS, input validation, HTTPS in any deployed environment.

### Service-to-service token passing (JWT only)

Authentication and authorization use only JWT. OAuth is not used in this project. This is how one service passes the token to another:

1. The client sends `Authorization: Bearer <token>` to api-gateway.
2. The gateway validates the JWT and forwards the same token to the downstream service in the `Authorization` header.
3. The receiving service (for example booking-service) validates the JWT itself with auth-service's public key (RS256, through the JWKS endpoint) and keeps it in a ThreadLocal for the current request.
4. When that service calls another service over HTTP (for example booking-service to catalog-service), a Feign or RestTemplate interceptor reads the JWT from the ThreadLocal and adds it to the outgoing `Authorization` header.
5. The called service validates the JWT itself again and uses its claims (user ID, roles) for authorization. It does not trust headers such as `X-User-Id` on their own.

This applies to HTTP calls only. Kafka events do not carry the JWT; they carry `userId` in the event envelope.

## 11. REST API summary (Added)

| Method and path | Service | Purpose |
| --- | --- | --- |
| POST /auth/register, /auth/login, /auth/refresh, /auth/logout | auth-service | Authentication |
| GET /.well-known/jwks.json | auth-service | Public keys |
| GET /movies, /shows, /shows/{id} | catalog-service | Browse |
| GET /shows/{id}/seats | seat-lock-service + catalog | Seat map: available, locked, booked |
| POST /bookings (Idempotency-Key header) | booking-service | Create booking and request lock |
| GET /bookings/{id}, GET /bookings | booking-service | Status and history |
| POST /bookings/{id}/cancel | booking-service | Cancel |
| POST /payments, POST /payments/callback | payment-service | Pay |

## 12. Hard parts and how to solve them

| Hard part | Approach |
| --- | --- |
| Idempotent seat locking | Idempotency key stored per booking; same key returns the same result; lock owner is `bookingId` |
| Retry + DLQ | Spring Kafka `@RetryableTopic`, `ErrorHandlingDeserializer`, DLQ monitoring |
| Key-based ordering | Kafka key `showId:seatId` (or `showId` for per-booking messages) |
| Timeout and expiry flow | Redis TTL plus ZSET-based expiry job plus booking-side safety-net job |
| Concurrency guard | Atomic Lua lock; Postgres unique constraint as final guard |
| JWT propagation | Gateway forwards token; Feign interceptor for HTTP; `userId` in events for Kafka |
| Cloud Kafka config | `SASL_SSL`, mechanism `PLAIN`, bootstrap servers and API key/secret from environment variables |
| Dual write problem **(Added)** | Transactional outbox plus relay publisher |
| Duplicate processing **(Added)** | `processed_events` table; dedupe on `eventId` |

## 13. Failure scenarios to handle (Added)

- Two users lock the same seat at the same time: one succeeds, one gets `seat-lock-failed`.
- Partial multi-seat lock: all-or-nothing; no seats stay locked after a failure.
- Payment succeeds after the lock expired: booking stays `EXPIRED`, refund event is published.
- Payment fails or is abandoned: lock expires, booking becomes `EXPIRED`.
- Redis restarts and loses locks: the Postgres unique constraint prevents double booking; affected `LOCKED` bookings fail at confirmation.
- Kafka message delivered twice: idempotent consumers ignore the duplicate.
- Poison message: sent to the DLQ without blocking the partition.
- seat-lock-service is down: bookings stay `PENDING_LOCK`; a timeout job marks them `FAILED` after a limit.
- Notification fails: retried, then dead-lettered; the booking is not affected.

## 14. Infrastructure and operations (Added)

- Docker Compose with: Kafka (plus Zookeeper or KRaft), Redis, MySQL 8 (one database per service), Zipkin, and all services on an internal network. Only the gateway publishes a port.
- Service discovery: Docker DNS names for the Compose setup (Eureka is optional).
- Centralized config through environment variables or Spring Cloud Config.
- Health checks (`/actuator/health`) and Compose `depends_on` conditions.
- **Observability:** Micrometer Tracing with Zipkin, correlation ID in every log line, Actuator metrics (Kafka lag, lock success/failure counts, expiry counts).
- **Logging:** structured logs with `correlationId`, `bookingId`, `userId`.

## 15. Testing plan (Added)

- Unit tests for the booking state machine and lock logic.
- Integration tests with Testcontainers (Kafka, Redis, PostgreSQL).
- **Concurrency test:** many threads try to lock the same seat; exactly one wins.
- Expiry test: lock a seat, wait for the TTL, verify `seat-lock-expired` and booking `EXPIRED`.
- Idempotency test: send the same request and the same event twice; verify one result.
- DLQ test: publish a bad message and verify it lands in the DLQ.
- Security tests: expired token, forged token, spoofed `X-User-Id`, accessing another user's booking.
- Optional load test (k6 or Gatling) on the booking endpoint.

## 16. Suggested build order

1. **Foundation:** Docker Compose (Kafka, Redis, Postgres), parent POM, shared event library.
2. **auth-service** and **api-gateway:** register, login, RS256 JWT, JWKS, gateway validation.
3. **catalog-service:** movies, shows, seat layouts.
4. **seat-lock-service:** atomic Redis locking, TTL, expiry ZSET job, idempotency.
5. **booking-service:** state machine, outbox, Kafka consumers, idempotency key.
6. **payment-service:** mock payment and callbacks, late payment handling.
7. **notification-service:** consumers, retry, DLQ.
8. **Hardening:** rate limiting, observability, resilience, security tests.
9. **Testing and polish:** Testcontainers, concurrency tests, README, architecture diagram, demo UI (optional).

## 17. Open decisions to confirm

- Sync REST or async Kafka for the lock request (this document assumes async).
- Whether payment-service is a separate service or part of booking-service.
- One Kafka message per booking or per seat for lock requests.
- Hosted Kafka (Confluent Cloud, Redpanda, Aiven) or local Docker only.
- Whether to build a UI (Thymeleaf or React) or test through Postman/Swagger.

* How a Kafka consumer authenticates an HTTP call to another service, since there is no user JWT on the Kafka path.
