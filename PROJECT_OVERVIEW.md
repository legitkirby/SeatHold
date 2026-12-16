# SeatHold — Complete Project Architecture and Technical Reference

> Generated from the project source and configuration present in this checkout. It describes the implemented code and its configured limits; it does not claim that external services, credentials or deployments are currently available.

## At a glance

SeatHold is an event discovery and ticket reservation system. The repository combines a Java 17 / Spring Boot 3.0.2 Maven multi-module backend, a Spring Cloud Gateway public entry point, four service modules, a shared library, two independent Vue web source trees, and a separate Ionic Vue/Capacitor mobile client. MySQL stores service data; Redis caches selected event queries; Nacos supplies service discovery and optional configuration; OpenFeign is used for backend service calls; Sentinel rules are defined for selected order/payment operations.

## Repository map

| Path | Role |
|---|---|
| `pom.xml` | Maven parent, Java version and dependency management; aggregates six modules |
| `api-gateway/` | Spring Cloud Gateway routing, CORS and JWT request filter |
| `seathold-common/` | Shared API envelope, business exception and error-code classes |
| `service-user/` | Accounts/authentication, profile, favorites, notifications, interests, recommendations, alerts |
| `service-event/` | Event catalog, seats/inventory, reviews and caching |
| `service-order/` | Reservations/orders, ticket records, waitlist and expiry |
| `service-payment/` | Payment intents, provider abstractions, sandbox/wallet and conditional Stripe integration |
| `db/` | MySQL schema provisioning and sample Nacos configuration |
| `docker-compose.yml` | MySQL container only; Nacos and Redis are expected separately |
| `seathold-web/` | Primary Vue 3 + Vite website |
| `seathold-web copy/` | Separate duplicate/alternate Vue website source; package dependencies differ and feature parity is not guaranteed |
| `seathold-mobile/` | Separate Ionic Vue + Capacitor mobile application with Android/iOS project configuration |

Backend service code follows the usual `controller`, `service`, `mapper`, `entity`, `dto`, `client`, and `config` packages. Each service has a POM, `application.yml`, and SQL schema. Frontends keep their own package manifests and lockfiles.

## Architecture

```mermaid
flowchart LR
  Web[Vue web client] -->|REST + JWT| Gateway[Spring Cloud Gateway]
  Mobile[Ionic Vue / Capacitor client] -->|REST + JWT| Gateway
  Gateway -->|Nacos discovery / LoadBalancer| User[service-user]
  Gateway --> Event[service-event]
  Gateway --> Order[service-order]
  Gateway --> Payment[service-payment]
  User --> UserDB[(MySQL: seathold_user)]
  Event --> EventDB[(MySQL: seathold_event)]
  Event --> Redis[(Redis cache)]
  Order --> OrderDB[(MySQL: seathold_order)]
  Payment --> PaymentDB[(MySQL: seathold_payment)]
  Order -. OpenFeign .-> Event
  Order -. OpenFeign .-> User
  Order -. OpenFeign .-> Payment
  Payment -. OpenFeign .-> Order
  Payment -. OpenFeign .-> User
  Payment --> Stripe[Stripe if configured]
```

### Gateway and request identity

The gateway defaults to port `7001`. Routes in `api-gateway/src/main/resources/application.yml` forward `/api/users/**`, `/api/events/**`, `/api/orders/**`, `/api/waitlist/**`, and `/api/payments/**` to the corresponding Nacos-discovered service. `AuthFilter.java` removes client-supplied `X-User-Id` and `X-User-Role` headers. For protected routes it validates the bearer JWT, extracts subject/role and inserts trusted identity headers before forwarding. Login/register, selected event/review reads, provider callbacks and waitlist event queue paths are allowed without JWT according to the filter's explicit rules. Review `AuthFilter.isPublic()` for exact behavior.

### Service responsibilities

- **User** (`service-user`): `UserController` handles registration, login, current profile and wallet top-up. `SocialController` handles favorites and notifications. `EventDiscoveryController` handles alert preferences, interests and recommendation output; it also runs a scheduled alert check. `InternalUserController` provides service-to-service lookup/debit/credit operations. `UserService` applies password verification and creates login responses; `JwtUtil` issues JWTs; `PasswordConfig` configures BCrypt.
- **Event** (`service-event`): `EventController` supports event create/list/detail/seats; `ReviewController` handles review listing/creation; `InternalSeatController` handles private seat hold/release/confirm transitions. `EventService` queries catalog data and caches list/detail results. `SeatMapper` performs inventory persistence. `EventCatalogSeed` supplies startup catalog data where configured.
- **Order** (`service-order`): `OrderController` exposes hold/pay/cancel/detail/list. `OrderService` orchestrates reservation creation, calls internal event seat operations and related user/payment operations. `ExpiryTask` expires timed-out holds. `WaitlistController` supports joins, queue display, leave, decline, claim, and scheduled promotion/offers. Order entities include order, items and ticket records.
- **Payment** (`service-payment`): `PublicPaymentController` exposes payment configuration, intent creation/query/list, sandbox simulation, status reconciliation and callback handling. `PaymentIntentService` and `PaymentService` handle lifecycle and settlement. `PaymentProvider` abstracts the integration; sandbox/wallet and Stripe provider implementations live in `provider/`. Stripe is conditionally activated only when its secret is configured. `PaymentExpiryTask` expires intents.
- **Common** (`seathold-common`): `Result`, `BusinessException`, and `ErrorCode` give services a shared response and error vocabulary.

### Inter-service calls and registration

Nacos defaults to `localhost:8848`. Gateway `lb://service-*` URIs use Spring Cloud LoadBalancer and registry discovery. All service `application.yml` files identify service names and discovery settings. Order has `bootstrap.yml` for Nacos config and `db/nacos/service-order.yaml` as a sample configuration. OpenFeign clients are:

- `service-order/.../client/EventClient.java` → event internal seat mutations.
- `EventQueryClient.java` → public event detail lookup.
- `UserClient.java` → user service.
- `PaymentClient.java` → payment service.
- `service-payment/.../client/OrderClient.java` → order lookup/mark-paid.
- `service-payment/.../client/UserClient.java` → wallet debit/credit.

Feign timeout values are configured in order/payment YAML. Some functionality bypasses Feign and uses cross-schema SQL directly; see persistence notes.

### Persistence and entities

MySQL databases are configured as `seathold_user`, `seathold_event`, `seathold_order`, and `seathold_payment`. `db/init/01-databases.sql` provisions schemas and a shared service account template. Each service schema uses MyBatis-Plus mapper/entity classes, with `spring.sql.init` loading its own schema file.

| Database | Tables | Main purpose |
|---|---|---|
| `seathold_user` | `t_user` | Login identity, role/status, password hash and wallet balance |
|  | `t_favorite` | User-to-event favorites |
|  | `t_notification` | In-app notifications and read state |
|  | `t_event_alert` | Event availability/price thresholds and notification flags |
|  | `t_user_interest` | User-selected recommendation interests |
| `seathold_event` | `t_event` | Event metadata, category/city/date/price and seat grid dimensions |
|  | `t_seat` | Per-seat location, price, inventory state and hold reference |
|  | `t_event_review` | User reviews linked to event/order |
| `seathold_order` | `t_order` | User/event reservation, amount, status and deadline |
|  | `t_order_item` | Seats/prices in an order |
|  | `t_ticket` | Issued ticket code associated with order/seat |
|  | `t_waitlist` | Queue entries, status and offer expiry |
| `seathold_payment` | `t_payment` | Settled payment associated with order |
|  | `t_payment_intent` | Intent purpose/provider/method/status, expiry and provider client data |

Although database naming is per-service, `WaitlistController` and portions of order code issue direct SQL into `seathold_event` and `seathold_user`. Therefore this implementation uses a cross-schema DB account; it is not strict database isolation per service.

### Seat reservation and concurrency

The front end submits requested event/seats to `POST /api/orders/hold`. `OrderService` requests an atomic hold from `service-event` through `EventClient`. The event service updates seat state through its internal controller/mapper; order/item rows are then persisted with a deadline. Payment success leads to order payment/seat confirmation; cancellation or expiry releases the seat hold. An order expiry scheduler handles stale reservations. This is a multi-service sequence, not a distributed transaction, so the code relies on conditional updates, state checks, and recovery paths to limit conflicting claims.

`SentinelConfig` defines a 5-QPS flow rule for `order-hold` and an exception-ratio degradation rule for `call-payment`; `OrderController` explicitly enters the hold resource. The order YAML sets OpenFeign Sentinel integration disabled, so the declared Feign integration should not be represented as active without checking the current configuration.

```mermaid
sequenceDiagram
  actor Buyer
  participant UI as Web/mobile client
  participant GW as Gateway
  participant O as Order service
  participant E as Event service
  participant P as Payment service
  Buyer->>UI: choose event and seats
  UI->>GW: POST /api/orders/hold with JWT
  GW->>O: validate JWT and forward identity
  O->>E: Feign request to hold seats
  E-->>O: seat hold result
  O-->>UI: order and hold deadline
  UI->>GW: POST /api/payments/intents
  GW->>P: create persisted payment intent
  P-->>UI: intent / provider client secret
  UI->>P: confirm with sandbox or Stripe client
  UI->>GW: POST /api/payments/{id}/sync
  P->>O: mark order paid through Feign
  O->>E: confirm held seats
  P-->>UI: reconciled payment result
```

### Redis, Sentinel, and Nacos status

- Redis is configured in `service-event/src/main/resources/application.yml`; `CacheConfig` enables Spring Cache, JSON serialization and a 60-second default TTL. `EventService` annotates event list/detail query methods for caching. Redis is not started by the project compose file.
- Sentinel rule definitions are in `service-order/.../config/SentinelConfig.java`; see the note above about Feign Sentinel being disabled in YAML. A Sentinel dashboard/container is not included in compose.
- Nacos registration/discovery is configured for gateway/services. A sample order-service remote config exists under `db/nacos`; Nacos itself is not included in compose.

### Payments

The client first fetches `/api/payments/config`, then requests an intent from the backend. The backend persists the intent and selects a provider. Web card checkout uses Stripe.js Elements when Stripe mode is enabled. Mobile checkout uses the Capacitor Stripe PaymentSheet with the backend-issued client secret. A client confirmation is reconciled with `/api/payments/{id}/sync`; the payment service marks the order paid via Feign, then seat/order state is finalized. Sandbox simulation and wallet paths are implemented. The presence of Apple Pay/Google Pay/Alipay/WeChat method labels is not proof of live provider integrations: source comments state these are simulated in this project; Stripe requires external configuration. Card details should be entered only through provider SDKs and are not intended to be stored by SeatHold.

## Authentication model

1. User posts username/password to `POST /api/users/login`.
2. User service checks the password hash and returns a JWT.
3. Web/mobile API clients send `Authorization: Bearer ...`.
4. Gateway validates signature and expiration, strips user headers supplied by the caller, then derives identity headers from claims.
5. Controllers scope reads/writes by the gateway-provided user ID.

Password hashes use BCrypt. Web and mobile retain the token client-side; the mobile `tokenStorage.js` uses a Capacitor-compatible secure-storage plugin on native platforms. Authentication secrets must be identical across the token issuer and gateway verifier.

## Frontends

### `seathold-web`
Vue 3, Vue Router, Axios, Vite, Stripe.js. Main source is in `src/` (views, components, router, API helpers, styles and venue map). Its `package-lock.json` records installed dependency resolution.

### `seathold-web copy`
A separate Vue 3/Vite source tree. It has its own manifest and lockfile, lacks Stripe.js as a declared dependency and may not have the same endpoints/features as the primary site. For example, it should be checked independently for feature parity rather than assumed to be a mirror.

### `seathold-mobile`
Ionic Vue, Vue Router integration, Axios, Capacitor Android/iOS, secure storage, Stripe plugin, QR code and icon dependencies. Mobile source includes login, home, explore/search, event details, seat selection, checkout, tickets, favorites, profile and feature pages. API calls flow through `src/http.js`; route configuration is in `src/router.js`; native token handling is in `src/tokenStorage.js`. Capacitor configuration and platform projects are included. Phone testing requires configuring an API gateway host reachable over the network and installing platform toolchains.

## API reference

Unless noted, public endpoints below are routed through `http://localhost:7001` and require `Authorization: Bearer <JWT>`. Exact DTO shapes/validation are in the named controller files. `Result` is the shared response wrapper in most endpoints.

### User/auth — `service-user`

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/users/register` | Register (public) |
| POST | `/api/users/login` | Login and issue token (public) |
| GET | `/api/users/me` | Current profile |
| POST | `/api/users/me/topup` | Wallet top-up |
| GET, POST, DELETE | `/api/users/me/favorites[/{eventId}]` | Read/add/remove favorites |
| GET | `/api/users/me/notifications` | List notifications |
| GET | `/api/users/me/notifications/unread-count` | Unread count |
| POST | `/api/users/me/notifications/{id}/read` | Mark notification read |
| POST | `/api/users/me/notifications/read-all` | Mark all read |
| GET, POST | `/api/users/me/alerts` | List/create event alerts |
| POST | `/api/users/me/alerts/{id}/disable` | Disable alert |
| GET, PUT | `/api/users/me/interests` | Read/save interests |
| GET | `/api/users/me/recommendations` | Personalized or popular event recommendations |

Internal user routes: `/internal/users/{id}`, `/internal/users/{id}/debit`, `/internal/users/{id}/credit`.

### Events/reviews — `service-event`

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/events?page=&size=&category=&city=&q=&sort=` | List/search/filter events (public) |
| GET | `/api/events/{id}` | Event detail (public) |
| GET | `/api/events/{id}/seats` | Seat inventory (public) |
| POST | `/api/events` | Create event (admin required) |
| GET | `/api/events/instance-info` | Instance info (public route) |
| GET | `/api/events/{eventId}/reviews` | List reviews (public) |
| POST | `/api/events/{eventId}/reviews` | Create review |
| GET | `/api/events/{eventId}/reviews/mine` | Current user's reviews |

Internal seat routes: POST `/internal/seats/hold`, `/internal/seats/release`, `/internal/seats/confirm`.

### Orders/waitlist — `service-order`

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/orders/hold` | Hold seats/create order |
| POST | `/api/orders/{id}/pay` | Pay/complete order |
| POST | `/api/orders/{id}/cancel` | Cancel order |
| GET | `/api/orders/{id}` | Order detail |
| GET | `/api/orders?status=` | Current user's orders |
| POST | `/api/waitlist` | Join waitlist for a held/sold seat |
| GET | `/api/waitlist` | Current user's active waitlist |
| GET | `/api/waitlist/events/{eventId}/queue` | Event queue counts per seat (public route) |
| DELETE | `/api/waitlist/{id}` | Leave waitlist |
| POST | `/api/waitlist/{id}/decline` | Decline offer |
| POST | `/api/waitlist/{id}/claim` | Claim an offered seat |

Internal order routes include GET `/internal/orders/{id}` and POST `/internal/orders/{id}/mark-paid`.

### Payments — `service-payment`

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/payments/config` | Payment options and public payment config (public) |
| POST | `/api/payments/intents` | Create payment intent |
| GET | `/api/payments/{id}` | Retrieve payment |
| GET | `/api/payments` | List current user's payments |
| POST | `/api/payments/{id}/simulate` | Sandbox simulation |
| POST | `/api/payments/{id}/sync` | Reconcile provider status |
| POST | `/api/payments/callback/{provider}` | Provider callback/webhook, signature based |

Internal payment endpoints include `/internal/payments/pay`, `/internal/payments/refund`, and `/internal/payments/by-order/{orderId}`. Check `PublicPaymentController` and DTO classes for exact request bodies.

## Technology/dependency index

| Technology | Exact implementation locations |
|---|---|
| Java 17, Spring Boot 3.0.2, Maven | Root `pom.xml`; service POMs; `*ServiceApplication.java` |
| Spring Cloud 2022.0.0, Alibaba Cloud | Root `pom.xml` dependency management; gateway/service POMs and YAML |
| Gateway, Nacos discovery, LoadBalancer | `api-gateway/pom.xml`; gateway `application.yml`; `GatewayApplication.java` |
| JWT (jjwt 0.11.5) | `api-gateway/.../AuthFilter.java`; `service-user/.../util/JwtUtil.java`; root POM |
| Password hashing | `service-user/.../config/PasswordConfig.java`; `UserService.java` |
| OpenFeign | order `client/` classes; payment `client/` classes; service POMs |
| MyBatis-Plus 3.5.5 | Root POM; mapper/entity packages in each service |
| MySQL | All service `application.yml`; all `schema.sql`; `db/init/01-databases.sql`; `docker-compose.yml` |
| Redis + Spring Cache | `service-event/.../config/CacheConfig.java`; `EventService.java`; event `application.yml` |
| Sentinel | `service-order/.../config/SentinelConfig.java`; `OrderController.java`; order `application.yml` |
| Stripe Java / Stripe.js | `service-payment/pom.xml`; `provider/StripePaymentProvider.java`; web `src/lib/stripe.js`, `src/components/StripeCardStage.vue`; mobile checkout page |
| Vue web | `seathold-web/package.json`, `seathold-web/src/`; alternate `seathold-web copy/` |
| Ionic Vue/Capacitor | `seathold-mobile/package.json`, `src/`, `capacitor.config.json`, `android/`, `ios/` |
| Docker | `docker-compose.yml` (MySQL only) |

## Running locally (overview)

Prerequisites: Java 17, Maven, Node/npm, Docker, MySQL 8, Nacos, and Redis. Set database credentials and secrets described below. Provision four databases and a DB account with cross-schema grants because order/waitlist code reads or writes related service tables. Start Nacos and Redis separately: they are not in the checked-in compose stack. Build backend from root with `mvn package` (optionally `-DskipTests`), then start user/event/order/payment/gateway modules. Default local ports: gateway `7001`, event `8081`, user `8071`, order `8091`, payment `8101`; Nacos `8848`, Redis `6379`, MySQL `3306`. Start a frontend independently with `npm ci && npm run dev` inside its directory. For mobile, use its README and `npm run cap:sync`; configure a gateway URL reachable from the phone and have Android Studio/Xcode installed for native builds.

`docker-compose.yml` starts MySQL only. Its comments explain the separately launched Nacos/Redis containers. It is not a one-command deployment for the complete stack.

## Credentials/configuration notes

The original service configs contain local development credentials/demo JWT/payment secrets and a startup seed password. Do not copy those values into public documentation. Configure locally through environment variables or your secrets manager:

| Setting | Purpose |
|---|---|
| `MYSQL_ROOT_PASSWORD` | MySQL container root password |
| `DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASSWORD` | All service DB connections |
| `SEATHOLD_JWT_SECRET` | Shared JWT signing and gateway verification secret (random, at least 32 bytes) |
| `PAYMENT_SANDBOX_SECRET` | Sandbox callback HMAC key |
| `STRIPE_SECRET_KEY`, `STRIPE_PUBLISHABLE_KEY`, `STRIPE_WEBHOOK_SECRET` | Optional Stripe mode and webhook validation |
| `SEATHOLD_ADMIN_INITIAL_PASSWORD` | Local startup-created admin account password |

`db/init/01-databases.sql` uses user/password placeholders; plain SQL does not expand environment variables. Replace them locally or provision the account/grants separately before initializing a new data volume. Set mobile/web API base URLs to the actual gateway address. Keep Stripe secret keys backend-only.

## Configured vs implemented / caveats

- Nacos discovery/config and Redis cache are configured in code, but neither Nacos nor Redis is in `docker-compose.yml`.
- Redis caching applies to event listing/detail methods and is configured with a 60-second cache TTL.
- Sentinel rules exist for hold rate limiting/payment degradation. The order YAML disables Sentinel integration for OpenFeign, so do not claim Feign circuit breaking is active as configured.
- Reservation state transitions span services without a distributed transaction; conditional database updates and expiry/recovery paths coordinate state.
- Stripe is optional and conditional on configuration. Wallet/sandbox functionality is present. Non-Stripe payment methods are described in code as simulated; do not imply configured live merchant acquiring.
- The second web folder is a separate, potentially stale copy. Its package manifest differs from the primary web frontend.
- Mobile source/native project files exist, but real device use still requires API host configuration, platform tooling/signing and external payment setup.
- Root `src/` and tests, if present, are additional project-level material; module tests remain under their Maven module paths.

## Files to consult next

- Gateway security/routing: `api-gateway/src/main/java/com/seathold/gateway/AuthFilter.java`, `api-gateway/src/main/resources/application.yml`.
- User/auth: `service-user/src/main/java/com/seathold/user/controller/`, `service-user/src/main/java/com/seathold/user/service/UserService.java`, `service-user/src/main/java/com/seathold/user/util/JwtUtil.java`.
- Event/seat state: `service-event/src/main/java/com/seathold/event/controller/`, `service-event/src/main/java/com/seathold/event/mapper/SeatMapper.java`, `service-event/src/main/java/com/seathold/event/service/EventService.java`.
- Reservation/waitlist: `service-order/src/main/java/com/seathold/order/service/OrderService.java`, `service-order/src/main/java/com/seathold/order/controller/`.
- Payment: `service-payment/src/main/java/com/seathold/payment/service/`, `service-payment/src/main/java/com/seathold/payment/provider/`.
- Database models: `service-*/src/main/resources/schema.sql` and each `entity/` package.
- Frontend API flows: each frontend's `src/` tree and `package.json`.
