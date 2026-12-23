# Tomato Live — Order Dispatch and Live Tracking Backend

Production-grade Spring Boot 3.x (Java 17) backend for real-time food delivery order orchestration, spatial rider discovery, atomic asynchronous dispatch, HMAC-SHA256 payment webhooks, Server-Sent Events (SSE) live tracking, and database-grounded AI support.

---

## Architecture Overview

```mermaid
flowchart LR
    C[Customer / Restaurant / Rider / Admin] -->|JWT Bearer| SEC[Security & RateLimit Filter]
    SEC --> CTRL[REST & SSE Controllers]
    CTRL -->|Idempotency-Key| ORD[OrderService]
    CTRL -->|5s GPS Pings| RIDER[RiderService]
    CTRL -->|SSE Stream| TRK[TrackingService]
    CTRL -->|Order QA| SUP[SupportService]
    WH[Payment Gateway] -->|HMAC X-Signature| PAY[PaymentWebhookService]
    ORD -->|afterCommit READY| DQ[Async DispatchQueue]
    DQ --> DW[DispatchService Workers]
    DW -->|Nearest Online Riders| GEO[RiderGeoStore: Redis GEO / Local]
    DW -->|PESSIMISTIC_WRITE| DB[(MySQL 8 / H2)]
    SCH[Schedulers: 60s Offline & 30s Offer Expiry] --> DB
    SCH --> DQ
```

### Core Guarantees
- **Idempotent Order Creation (`POST /api/orders`)**: Requires `Idempotency-Key`, hashes the canonical payload (`SHA-256`), persists response in `idempotency_records` with a unique `(idempotency_key, endpoint)` constraint, returns the original order on replay, and rejects key reuse with a mismatched payload (`409 Conflict`).
- **Strict Order State Machine**: Enforces `PLACED → ACCEPTED → READY → PICKED_UP → DELIVERED` and pre-pickup `CANCELLED` (`PLACED`, `ACCEPTED`, `READY` only; `PICKED_UP → CANCELLED` rejected). Role & actor ownership verified per transition.
- **Asynchronous Dispatch Engine**: `READY` transitions enqueue `orderId` into `DispatchQueue` **only after DB commit** (`TransactionSynchronizationManager.afterCommit`). Background worker threads acquire `PESSIMISTIC_WRITE` locks on the `Order` and candidate `Rider` to guarantee one order can never have concurrent active offers or dual assignments.
- **30s Offer Expiry & Cascade**: `OfferTimeoutScheduler` expires unaccepted offers after 30 seconds and re-enqueues the order for the next eligible nearby rider (excluding previously offered riders).
- **60s Rider Offline Detection**: `RiderOfflineScheduler` + Redis heartbeat TTL (`60s`) automatically mark silent riders `OFFLINE` and remove them from the spatial GEO index.
- **Atomic Capacity Enforcement**: Rider acceptance uses pessimistic locks plus an atomic conditional update (`active_orders_count < capacity AND status = 'ONLINE'`).
- **HMAC-SHA256 Payment Webhook**: Validates raw request body against `X-Signature` using constant-time `MessageDigest.isEqual` with `PAYMENT_WEBHOOK_SECRET`, enforces amount match, prevents replay via `payment_events` primary key, and marks `PAID` only on `payment.succeeded`.
- **Bonus Features Implemented**:
  1. **Route Batching**: Riders with `capacity >= 2` already delivering from the same restaurant to a dropoff within `3.0 km` receive a dispatch score bonus.
  2. **Surge-Aware Dispatch**: Automatically widens search radius and balances load by remaining rider capacity when unassigned `READY` orders exceed `1.5x` available online riders.
  3. **Rate Limiting**: Configurable per-IP fixed-window rate limiter (`RateLimitFilter`).

---

## Package Structure

```text
com.tomato.live
├── config          # OpenAPI/Swagger and async worker pool configuration
├── controller      # Auth, Orders, Riders, Tracking (SSE), Payment Webhook, Support, Eval
├── dispatch        # DispatchQueue, DispatchService, RiderGeoStore (Redis + InMemory)
├── dto             # Validated request/response records
├── entity          # JPA entities & OrderStatus state machine
├── exception       # Custom ApiException hierarchy & GlobalExceptionHandler
├── payment         # HmacSignatureVerifier & PaymentWebhookService
├── repository      # Spring Data JPA repositories with pessimistic locking & atomic SQL
├── scheduler       # RiderOfflineScheduler (60s) & OfferTimeoutScheduler (30s)
├── security        # JwtTokenProvider, JwtAuthenticationFilter, SecurityConfig, RateLimitFilter
├── service         # AuthService, OrderService, RiderService
├── support         # Grounded rule-based SupportService
├── tracking        # SSE TrackingService & Haversine ETA calculator
└── util            # GeoUtils (Haversine) & HashUtils (SHA-256)
```

---

## Database Schema

Initialized automatically via JPA (`hibernate.ddl-auto`) or [`db/init.sql`](db/init.sql) for MySQL 8.0:
- `users`: Credentials, roles (`CUSTOMER`, `RESTAURANT`, `RIDER`, `ADMIN`), and linked `actor_id`.
- `customers`, `restaurants`, `riders`: Actor profiles, coordinates, `capacity`, `active_orders_count`, `last_location_at`, optimistic `@Version`.
- `orders`: Lifecycle timestamps, `status`, `payment_status`, `amount`, `rider_id`, `batch_group_id`, `@Version`.
- `delivery_offers`: `order_id`, `rider_id`, `status` (`PENDING`, `ACCEPTED`, `EXPIRED`, `REJECTED`, `CANCELLED`), `expires_at`, `@Version`.
- `payment_events`: `event_id` primary key for webhook replay protection.
- `idempotency_records`: Unique `(idempotency_key, endpoint)` store.
- `order_status_history`: Audit trail of every state transition.

---

## Setup & Execution

### Prerequisites
- Java 17 (`JAVA_HOME` pointing to JDK 17)
- Maven 3.9+
- Docker & Docker Compose (for MySQL 8.0 + Redis 7.2) **or** use the built-in `local` profile when MySQL/Redis are not running locally.

### Option A: Run with Docker Compose (MySQL 8.0 + Redis 7.2)
```bash
cp .env.example .env
docker compose up --build
```
The API will be available at `http://localhost:8080` and Swagger UI at `http://localhost:8080/swagger-ui.html`.

### Option B: Run Locally with External MySQL & Redis
```bash
# Ensure MySQL (port 3306) and Redis (port 6379) are running, and env vars are set
set PAYMENT_WEBHOOK_SECRET=whsec_aiopen_r2_test
mvn spring-boot:run
```

### Option C: Run Locally Without MySQL / Redis (`local` profile fallback)
If MySQL and Redis are unavailable on your machine, use the `local` profile (uses H2 in `MODE=MySQL` and the thread-safe `InMemoryRiderGeoStore`):
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

### Run Automated Tests
```bash
mvn test
```

### Run 100-Rider / 300-Order / 2-Minute Performance Simulation
Start the server (Option A, B, or C; for localhost load simulation set `RATE_LIMIT_RPM=20000` so single-IP synthetic traffic isn't rate-limited), then run:
```bash
python scripts/perf_simulation.py --base-url http://localhost:8080 --riders 100 --orders 300 --duration 120
```
The script seeds 100 riders, 10 restaurants, and 20 customers, creates/pays/readies 300 orders concurrently, simulates 5s rider GPS pings, offer polling, offer acceptance, and deliveries for 120 seconds, and audits invariants via `GET /api/eval/audit`.

---

## Required API Endpoints

| Method | Endpoint | Auth / Security | Description |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Register Customer / Restaurant / Rider / Admin |
| `POST` | `/api/auth/login` | Public | Obtain JWT token |
| `POST` | `/api/eval/actors` | Public (eval mode) / Admin | Seed actors with coordinates & `rider_capacity` |
| `GET` | `/api/eval/audit` | Public (eval mode) / Admin | Audit DB invariants (0 duplicate assignments / capacity overflows) |
| `POST` | `/api/orders` | JWT (`CUSTOMER`, `ADMIN`) | Create order (`Idempotency-Key` header required) |
| `POST` | `/api/orders/{id}/status` | JWT (Role-checked) | Transition order (`ACCEPTED`, `READY`, `PICKED_UP`, `DELIVERED`, `CANCELLED`) |
| `GET` | `/api/orders/{id}` | JWT (Owner / Admin) | Fetch order details |
| `GET` | `/api/orders/{id}/track` | JWT | Live SSE stream of order status, rider GPS, and ETA |
| `POST` | `/api/riders/{id}/location` | JWT (`RIDER`, `ADMIN`) | Update rider GPS coordinates (supports 5s pings) |
| `GET` | `/api/riders/{id}/offers` | JWT (`RIDER`, `ADMIN`) | Fetch pending delivery offers (`offer_id`, `order_id`) |
| `POST` | `/api/riders/{id}/offers/{offerId}/accept` | JWT (`RIDER`, `ADMIN`) | Accept offer atomically within 30s timeout |
| `POST` | `/api/payments/webhook` | HMAC-SHA256 (`X-Signature`) | Process payment webhook with replay protection |
| `POST` | `/api/support/ask` | JWT | Grounded AI support & delay classification |

Swagger UI: `http://localhost:8080/swagger-ui.html`  
Postman Collection: [`postman/TomatoLive.postman_collection.json`](postman/TomatoLive.postman_collection.json)

---

## GitHub Submission Steps
```bash
git init
git branch -M main
git add .
git commit -m "Tomato Live: complete order dispatch and live tracking backend"
git remote add origin https://github.com/<your-username>/<your-public-repo>.git
git push -u origin main
```
