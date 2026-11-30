# Movie Ticket Booking System

Event-driven microservices project with temporary Redis seat locks, RS256 JWT security, transactional outbox, Kafka retries/DLQ, and a reactive API Gateway.

## Architecture

```mermaid
flowchart LR
    Client --> GW["api-gateway (8080)"]
    GW --> AUTH["auth-service (8081)"]
    GW --> CAT["catalog-service (8082)"]
    GW --> LOCK["seat-lock-service (8083)"]
    GW --> BOOK["booking-service (8084)"]
    GW --> PAY["payment-service (8085)"]
    BOOK -- Feign + JWT --> CAT
    BOOK -- Outbox / Kafka --> KAFKA["Kafka (KRaft)"]
    KAFKA --> LOCK
    KAFKA --> BOOK
    KAFKA --> PAY
    KAFKA --> NOTIF["notification-service (8086)"]
    LOCK --> REDIS["Redis"]
    AUTH --> MYSQL["MySQL 8"]
    CAT --> MYSQL
    BOOK --> MYSQL
    PAY --> MYSQL
```

## Quickstart

1. Copy `.env.example` to `.env` if you want to customize credentials (defaults: MySQL user `root`, password `Shubham@mysql`).
2. Start infrastructure (MySQL, Redis, Kafka KRaft, Zipkin, MailHog):
   ```bash
   docker compose up -d
   ```
3. Build all modules:
   ```bash
   mvn clean test
   ```
4. Run each service (in separate terminals or IDE run configurations):
   - `auth-service` (port 8081)
   - `catalog-service` (port 8082)
   - `seat-lock-service` (port 8083)
   - `booking-service` (port 8084)
   - `payment-service` (port 8085)
   - `notification-service` (port 8086)
   - `api-gateway` (port 8080)

## End-to-End API Walkthrough (via Gateway `http://localhost:8080`)

1. **Register & Login:**
   - `POST /auth/register` `{ "email": "alice@example.com", "phone": "+919999999999", "password": "Password123!" }`
   - `POST /auth/login` -> returns `accessToken` + `refreshToken`
2. **Browse Catalog & Seat Map:**
   - `GET /movies`
   - `GET /shows`
   - `GET /shows/55555555-5555-5555-5555-555555555555/seats`
3. **Create Booking (Async Seat Lock, `202 Accepted`):**
   - `POST /bookings` with `Authorization: Bearer <token>` and `Idempotency-Key: <uuid>`
   - Body: `{ "showId": "55555555-5555-5555-5555-555555555555", "seatIds": ["A1", "A2"] }`
   - Poll `GET /bookings/{id}` until `status` is `LOCKED`.
4. **Pay & Confirm:**
   - `POST /payments` `{ "bookingId": "<id>", "amount": 500.00, "simulateFailure": false }`
   - Poll `GET /bookings/{id}` -> `status` becomes `CONFIRMED`.
5. **Cancel:**
   - `POST /bookings/{id}/cancel` -> `CANCELLED` (releases lock or emits `payment-refund-requested`).

## API Documentation (Swagger UI)

SpringDoc OpenAPI 3 is enabled on every service. After starting the services, open the Swagger UI in your browser:

| Service | Swagger UI | API Docs JSON |
|---|---|---|
| **API Gateway** (aggregated) | [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html) | [/v3/api-docs](http://localhost:8080/v3/api-docs) |
| **Auth Service** | [http://localhost:8081/swagger-ui.html](http://localhost:8081/swagger-ui.html) | [/v3/api-docs](http://localhost:8081/v3/api-docs) |
| **Catalog Service** | [http://localhost:8082/swagger-ui.html](http://localhost:8082/swagger-ui.html) | [/v3/api-docs](http://localhost:8082/v3/api-docs) |
| **Seat Lock Service** | [http://localhost:8083/swagger-ui.html](http://localhost:8083/swagger-ui.html) | [/v3/api-docs](http://localhost:8083/v3/api-docs) |
| **Booking Service** | [http://localhost:8084/swagger-ui.html](http://localhost:8084/swagger-ui.html) | [/v3/api-docs](http://localhost:8084/v3/api-docs) |
| **Payment Service** | [http://localhost:8085/swagger-ui.html](http://localhost:8085/swagger-ui.html) | [/v3/api-docs](http://localhost:8085/v3/api-docs) |
| **Notification Service** | [http://localhost:8086/swagger-ui.html](http://localhost:8086/swagger-ui.html) | [/v3/api-docs](http://localhost:8086/v3/api-docs) |

> **Tip — Bearer Auth in Swagger UI:** Click the **Authorize 🔒** button, paste your JWT access token (without the `Bearer ` prefix) into the `bearerAuth` field, and click *Authorize*. All subsequent "Try it out" requests will include the `Authorization: Bearer <token>` header automatically.
>
> The gateway Swagger UI shows a dropdown at the top-right to switch between individual service docs (auth, catalog, seat-lock, booking, payment).
