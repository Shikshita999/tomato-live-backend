# Tomato Live — Smart Food Delivery & Real-Time Tracking Platform

Full-stack food delivery platform featuring a **Spring Boot 3 (Java 17)** order-dispatch backend and a **React + TypeScript + Vite** responsive web application.

---

## Architecture Overview

```mermaid
flowchart LR
    UI[React + Vite Frontend :5173] -->|REST + JWT + SSE| SEC[Security, CORS & RateLimit Filter]
    SEC --> CTRL[Spring Boot Controllers :8080]
    CTRL -->|Idempotency-Key| ORD[OrderService]
    CTRL -->|5s GPS Pings| RIDER[RiderService]
    CTRL -->|SSE EventSource| TRK[TrackingService]
    CTRL -->|Order QA| SUP[SupportService]
    CTRL -->|Catalog & Menus| CAT[CatalogController]
    WH[Payment Gateway] -->|HMAC X-Signature| PAY[PaymentWebhookService]
    ORD -->|afterCommit READY| DQ[Async DispatchQueue]
    DQ --> DW[DispatchService Workers]
    DW -->|Nearest Online Riders| GEO[RiderGeoStore: Redis GEO / Local]
    DW -->|PESSIMISTIC_WRITE| DB[(MySQL 8 / H2)]
    SCH[Schedulers: 60s Offline & 30s Offer Expiry] --> DB
    SCH --> DQ
```

### Key Platform Capabilities
- **12-Page Responsive Frontend (`frontend/`)**: Landing Page, Auth (Login/Register), Customer Dashboard, Restaurant Kitchen Dashboard, Rider Dispatch Console, Admin Operations Dashboard, Restaurant & Menu Catalog, Shopping Cart, Checkout, SSE Live Order Tracking + AI Support, Order History, and Profile.
- **Idempotent Order Creation (`POST /api/orders`)**: Requires `Idempotency-Key`, hashes canonical request payloads (`SHA-256`), persists response in `idempotency_records`, returns original order on replay, and rejects mismatched payloads (`409 Conflict`).
- **Strict Order State Machine**: Enforces `PLACED → ACCEPTED → READY → PICKED_UP → DELIVERED` and pre-pickup `CANCELLED` (`PLACED`, `ACCEPTED`, `READY` only). Role & actor ownership enforced on every transition.
- **Asynchronous Dispatch Engine**: `READY` transitions enqueue `orderId` into `DispatchQueue` **only after DB commit**. Background workers acquire `PESSIMISTIC_WRITE` locks on `Order` and `Rider` to prevent concurrent offers or dual assignments.
- **30s Offer Expiry & 60s Rider Offline Detection**: `OfferTimeoutScheduler` expires unaccepted 30s offers and cascades to the next eligible rider; `RiderOfflineScheduler` + Redis 60s TTL keys mark silent riders `OFFLINE`.
- **HMAC-SHA256 Payment Webhook (`POST /api/payments/webhook`)**: Constant-time `X-Signature` verification using `PAYMENT_WEBHOOK_SECRET`, amount validation, and `payment_events` replay protection.
- **Live SSE Tracking & Grounded AI Support**: Real-time `EventSource` updates (`GET /api/orders/{id}/track`) with rider GPS coordinates, Haversine ETA, and database-grounded delay classification (`PAYMENT_PENDING`, `RESTAURANT_DELAY`, `RIDER_UNAVAILABLE`, `TRAFFIC_DELAY`, `ON_TIME`).

---

## Screenshots

| Landing Page (Desktop) | Restaurants & Menu |
|---|---|
| ![Landing Page](docs/screenshots/landing.png) | ![Restaurants Catalog](docs/screenshots/restaurants.png) |

| JWT Sign In / Register | Swagger OpenAPI Docs |
|---|---|
| ![Auth Page](docs/screenshots/auth.png) | ![Swagger UI](docs/screenshots/swagger.png) |

---

## Package & Project Structure

```text
├── src/main/java/com/tomato/live
│   ├── config          # AsyncConfig, OpenApiConfig (Swagger), DemoDataSeeder (local profile)
│   ├── controller      # Auth, Catalog, Orders, Riders, Tracking (SSE), PaymentWebhook, Support, Profile, Admin, Eval
│   ├── dispatch        # DispatchQueue, DispatchService, RiderGeoStore (Redis GEO + InMemory)
│   ├── dto             # Validated request/response records
│   ├── entity          # JPA entities & OrderStatus state machine
│   ├── exception       # ApiException hierarchy & GlobalExceptionHandler
│   ├── payment         # HmacSignatureVerifier & PaymentWebhookService
│   ├── repository      # JPA repositories with pessimistic locking & atomic SQL
│   ├── scheduler       # RiderOfflineScheduler (60s) & OfferTimeoutScheduler (30s)
│   ├── security        # JwtTokenProvider, JwtAuthenticationFilter, SecurityConfig (CORS + RBAC), RateLimitFilter
│   ├── service         # AuthService, OrderService, RiderService
│   ├── support         # Grounded AI SupportService
│   ├── tracking        # SSE TrackingService & Haversine ETA calculator
│   └── util            # GeoUtils & HashUtils
├── frontend/           # React 18 + TypeScript + Vite responsive web application
├── db/init.sql         # MySQL 8.0 schema script
├── scripts/            # perf_simulation.py (100 riders / 300 orders / 2-min benchmark)
└── postman/            # TomatoLive.postman_collection.json
```

---

## Setup & Exact Run Commands

### Prerequisites
- **Java 17** (`JAVA_HOME` pointing to JDK 17)
- **Maven 3.9+**
- **Node.js 20+** and **npm 10+** (for the frontend)
- **Docker & Docker Compose** (optional, for MySQL 8.0 + Redis 7.2)

### 1. Run Backend (Local Profile — No External DB Required)
The `local` profile uses H2 in `MODE=MySQL`, the in-memory spatial `RiderGeoStore`, and seeds sample restaurants, menus, riders, and non-production local demo accounts (`app.seed.enabled=true`):
```powershell
$env:PAYMENT_WEBHOOK_SECRET="whsec_aiopen_r2_test"
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```
*(Or package and run the executable JAR:)*
```powershell
mvn clean package -B
& "$env:JAVA_HOME\bin\java.exe" -jar target\tomato-live-1.0.0.jar --spring.profiles.active=local
```

### 2. Run Backend with MySQL 8.0 & Redis 7.2 (Docker Compose)
```bash
cp .env.example .env
docker compose up --build
```

### 3. Run Frontend (`http://localhost:5173`)
In a second terminal:
```powershell
cd frontend
npm install
npm run dev
```
For production builds:
```powershell
cd frontend
npm run build
```

### 4. Local Demo Accounts (`local` profile only)
When `app.seed.enabled=true` (enabled in `application-local.yml`, disabled in production `application.yml` and `application-test.yml`), the following local demo accounts are created on an empty DB (all use password `demo1234`):
- **Customer**: `customer_demo`
- **Restaurant**: `restaurant_demo` (`Spice Garden Bistro`)
- **Rider**: `rider_demo`
- **Admin**: `admin_demo`

You can also register fresh accounts of any role at `/auth` (`POST /api/auth/register`).

---

## Testing & Performance Verification

### Backend Unit & Integration Tests
```powershell
mvn test -B
```
Runs 16 automated tests across:
- `AuthAndOrderFlowIntegrationTest`
- `CatalogAdminProfileIntegrationTest`
- `DispatchAndConcurrencyIntegrationTest`
- `OrderStateMachineAndPaymentUnitTest`
- `RedisRiderGeoStoreUnitTest`

### 100-Rider / 300-Order / 2-Minute Dispatch Simulation
Start the backend with `RATE_LIMIT_RPM=20000`, then run:
```powershell
python scripts/perf_simulation.py --base-url http://localhost:8080 --riders 100 --orders 300 --duration 120
```

---

## API Documentation & Endpoints

- **Swagger UI**: `http://localhost:8080/swagger-ui.html`
- **OpenAPI Spec**: `http://localhost:8080/v3/api-docs`
- **Postman Collection**: [`postman/TomatoLive.postman_collection.json`](postman/TomatoLive.postman_collection.json)

| Method | Endpoint | Auth / Security | Description |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Register Customer / Restaurant / Rider / Admin |
| `POST` | `/api/auth/login` | Public | Obtain JWT token |
| `GET` | `/api/restaurants` | Public | List active partner restaurants (`q`, `cuisine`, `sort` query params) |
| `GET` | `/api/dishes/top` | Public | List top-rated available dishes across active restaurants |
| `GET` | `/api/restaurants/{id}/menu` | Public | Fetch restaurant menu items |
| `POST` | `/api/restaurants/{id}/menu` | JWT (`RESTAURANT`, `ADMIN`) | Add dish to restaurant menu |
| `POST` | `/api/orders` | JWT (`CUSTOMER`, `ADMIN`) | Create order (`Idempotency-Key` required) |
| `GET` | `/api/orders` | JWT (Role-scoped) | List orders for Customer / Restaurant / Rider / Admin |
| `GET` | `/api/orders/{id}` | JWT (Owner / Admin) | Get order details |
| `GET` | `/api/orders/{id}/history` | JWT (Owner / Admin) | Get order status transition timeline |
| `POST` | `/api/orders/{id}/status` | JWT (Role-checked) | Transition order (`ACCEPTED`, `READY`, `PICKED_UP`, `DELIVERED`, `CANCELLED`) |
| `GET` | `/api/orders/{id}/track` | JWT (Header or `?token=`) | Live SSE stream of order status, rider GPS, and ETA |
| `GET` | `/api/riders/{id}` | JWT (`RIDER`, `ADMIN`) | Get rider profile & capacity |
| `POST` | `/api/riders/{id}/location` | JWT (`RIDER`, `ADMIN`) | Update rider GPS coordinates (supports 5s pings) |
| `GET` | `/api/riders/{id}/offers` | JWT (`RIDER`, `ADMIN`) | Fetch pending delivery offers (`offer_id`, `order_id`) |
| `POST` | `/api/riders/{id}/offers/{offerId}/accept` | JWT (`RIDER`, `ADMIN`) | Accept offer atomically within 30s timeout |
| `POST` | `/api/payments/webhook` | HMAC-SHA256 (`X-Signature`) | Process payment webhook with replay protection |
| `POST` | `/api/support/ask` | JWT | Grounded AI support & delay classification |
| `GET` / `PUT` | `/api/profile` | JWT | View or update authenticated user profile |
| `GET` | `/api/admin/overview` | JWT (`ADMIN`) | Platform KPIs, queue depth, and rider fleet |
| `POST` | `/api/eval/actors` | Public (eval mode) / Admin | Seed actors with coordinates & `rider_capacity` |
| `GET` | `/api/eval/audit` | Public (eval mode) / Admin | Audit DB invariants (0 duplicate assignments / capacity overflows) |

---

## Known Limitations
- **Docker / External MySQL & Redis on Local Windows Host**: Docker, MySQL Server, and Redis Server were not installed on the development host used for verification, so live execution used the `local` Spring profile (`H2` in `MODE=MySQL` + `InMemoryRiderGeoStore`). `RedisRiderGeoStore` is verified via Mockito unit tests (`RedisRiderGeoStoreUnitTest`). To verify live MySQL 8.0 + Redis 7.2 in a Docker-enabled environment, run:
  ```bash
  cp .env.example .env
  docker compose up --build
  ```
- **Payment Gateway Simulation**: Checkout creates orders in `PENDING` payment status; orders transition to `PAID` only upon receiving a valid HMAC-SHA256 `X-Signature` webhook at `POST /api/payments/webhook` (no mock payment button is faked in the UI).
- **Java Toolchain**: Ensure `JAVA_HOME` points to JDK 17 when running `java -jar` if multiple JDK versions are installed on `PATH`.
