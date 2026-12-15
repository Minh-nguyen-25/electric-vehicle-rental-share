# GIAI ĐOẠN 1: BẢN ĐỒ KIẾN TRÚC DỰ ÁN EV RENT BACKEND

> Tài liệu lập bản đồ hệ thống (read-only audit) thực hiện dựa trên mã nguồn hiện tại của repository `/Users/mac/Downloads/backend`.

---

## 1. Tổng quan công nghệ, cấu trúc thư mục & cấu hình

### 1.1 Tech stack & Build (`pom.xml`)
- **Java**: `21` (`pom.xml:30`) — *Lưu ý môi trường audit hiện chỉ cài sẵn `temurin-17.jdk`, chưa có JDK 21 trên PATH.*
- **Framework**: `spring-boot-starter-parent` `4.1.0` (`pom.xml:5-9`)
- **Dependencies chính**:
  - `spring-boot-starter-webmvc`, `spring-boot-starter-json`, `spring-boot-starter-validation`
  - `spring-boot-starter-security`
  - `spring-boot-starter-data-jpa`, `postgresql`, `hibernate-spatial` (PostGIS / JTS `Point`)
  - `spring-boot-starter-data-redis` (Lettuce default)
  - `spring-boot-starter-websocket` (STOMP + SockJS + SimpleBroker)
  - `spring-boot-starter-mail`
  - `spring-boot-devtools` (`runtime`, `optional: true`)
  - `spring-dotenv` `4.0.0` (tự động nạp `.env`)
  - `lombok`
- **Database Migration**: **Không có** Flyway hay Liquibase. Hệ thống dùng `spring.jpa.hibernate.ddl-auto=update` (`src/main/resources/application.properties:14`) kết hợp `DataInitializer` (`src/main/java/evrent/util/DataInitializer.java`).
- **Docker / Container**: Không có `Dockerfile` hoặc `docker-compose.yml` trong repository.
- **Test**: Chỉ có 1 file test mặc định `src/test/java/evrent/backend/BackendApplicationTests.java` (chỉ có `contextLoads()` rỗng). Ngoài ra có các script test JS thủ công ở thư mục gốc (`test-api.js`, `test-auth.js`, `test-auth-token.js`, `test-get-vehicles.js`, `simulator.js`).
- **File rác / dữ liệu nhạy cảm tồn tại trong git**: `ClearDb.java`, `ClearDb.class`, `dump.rdb`, `evrent.db`, `uploads/chat/...` đang được track trong git (`git ls-files`).

### 1.2 Cấu trúc package (`src/main/java/evrent/`)
| Package | Vai trò | Số lượng file |
|---|---|---|
| `evrent` | Entry point `EvRentApplication` (`@EnableScheduling`, timezone `Asia/Ho_Chi_Minh`) | 1 |
| `evrent.annotation` | `@RateLimit` | 1 |
| `evrent.config` | `SecurityConfig`, `CorsConfig`, `RedisConfig`, `WebSocketConfig`, `WebSocketAuthInterceptor`, `WebMvcConfig` | 6 |
| `evrent.controller` | 19 REST Controllers (thuê xe, auth/OAuth, thanh toán/webhook, tracking, ride-sharing, chat, admin) | 19 |
| `evrent.dto` | 48 DTOs (request/response/pending Redis objects) | 48 |
| `evrent.entity` | 18 JPA Entities (PostgreSQL + PostGIS) | 18 |
| `evrent.enums` | 18 Enums (`Role`, `RentalStatus`, `PaymentStatus`, `VehicleStatus`, `TripBookingStatus`, v.v.) | 18 |
| `evrent.exception` | `BadRequestException`, `ResourceNotFoundException`, `TooManyRequestsException`, `GlobalExceptionHandler` | 4 |
| `evrent.integration` | `VietQRClient` | 1 |
| `evrent.repository` | 18 Spring Data JPA Repositories | 18 |
| `evrent.security` | `JwtAuthenticationFilter`, `JwtService`, `ProfileUserDetailsService`, `RateLimitAspect`, `SecurityUtils` | 5 |
| `evrent.service` + `impl` | Interfaces, subscribers Redis Pub/Sub, schedulers, mock telemetry, services nghiệp vụ | 57 |
| `evrent.util` | `CommissionScheduler`, `DataInitializer`, `LocationBatchSyncTask`, `VietQRUtils` | 4 |

### 1.3 Cấu hình (`src/main/resources/application.properties` & `.env.example`)
- `server.port=8080`, `spring.jackson.time-zone=Asia/Ho_Chi_Minh`
- `spring.jpa.hibernate.ddl-auto=update`, `spring.jpa.show-sql=true`
- `app.cors.allowed-origins=http://localhost:3000,http://localhost:5173,*`
- `app.jwt.secret=${JWT_SECRET:change-me-in-production}`, `app.jwt.expiration-days=7`
- `app.tracking.redis-channel=vehicle_location_updates`, `app.tracking.batch-cron=0 */5 * * * *`
- `app.vietqr.*`, `app.bank-transfer.webhook-secret`, `payos.*`, `spring.mail.*`, `spring.data.redis.*`

---

## 2. Sơ đồ kiến trúc hệ thống (Mermaid)

```mermaid
flowchart TB
    subgraph Clients["Clients & Devices"]
        Web["Frontend Web App (React/Vite)"]
        GPS["GPS Device / Mock Simulator"]
        WSClient["STOMP / SockJS Client"]
    end

    subgraph External["External Services"]
        Google["Google OAuth2 (tokeninfo / userinfo)"]
        Facebook["Facebook Graph API (/me)"]
        VietQR["VietQR API (api.vietqr.io/v2/generate)"]
        PayOS["PayOS API & Webhook"]
        BankWH["Bank Transfer Webhook Caller (Casso-style chưa triển khai chính thức)"]
        SMTP["SMTP Server (Mailtrap)"]
        OSRM["OSRM Public Routing (router.project-osrm.org)"]
    end

    subgraph App["Spring Boot Backend (Port 8080)"]
        Sec["SecurityFilterChain + JwtAuthenticationFilter"]
        AOP["RateLimitAspect (@RateLimit AOP)"]
        Ctrl["19 REST Controllers"]
        WS["WebSocketConfig + WebSocketAuthInterceptor (/ws/tracking, /ws/chat)"]
        Svc["Service Layer (Auth, Rental, Payment, Trip*, Tracking, Admin, Commission)"]
        Sched["Schedulers: RentalTimeoutService (1m), LocationBatchSyncTask (5m), CommissionScheduler (10th), MockTelemetryService (5s)"]
        Sub["Redis MessageListeners: RedisMessageSubscriber, TheftAlertSubscriber, ChatRedisSubscriber"]
    end

    subgraph Data["Data & Cache Infrastructure"]
        PG[("PostgreSQL + PostGIS")]
        Redis[("Redis: OTP, PendingReg, OAuthLink, RateLimit, ZSET Slots, GEO, Pub/Sub")]
        FS[("Local Filesystem: uploads/chat/")]
    end

    Web -->|REST HTTPS + JWT| Sec
    Sec --> AOP --> Ctrl --> Svc
    WSClient <-->|STOMP over SockJS| WS
    WS --> Sub
    GPS -->|POST /tracking/location permitAll| Sec

    Svc -->|Auth / UserInfo| Google
    Svc -->|UserInfo| Facebook
    Svc -->|Tạo QR chuyển khoản| VietQR
    Svc -->|Tạo link PayOS Commission| PayOS
    PayOS -->|POST /api/webhooks/payos| Sec
    BankWH -->|POST /payments/webhook/bank-transfer| Sec
    Svc -->|OTP / Temp Password| SMTP
    Svc -->|Driving Distance| OSRM

    Svc <-->|JPA / Hibernate Spatial| PG
    Svc <-->|Lua Scripts / Hash / GEO / String| Redis
    Svc -->|Publish vehicle_location_updates| Redis
    Redis -->|Pub/Sub| Sub
    Sub -->|SimpMessagingTemplate /topic/*| WSClient
    Svc -->|Upload media| FS
    Sched --> PG
    Sched --> Redis
```

### Vai trò các thành phần dữ liệu & tích hợp
1. **PostgreSQL + PostGIS**: Lưu trữ thực thể nghiệp vụ (`profiles`, `user_providers`, `vehicles` với cột `geometry(Point, 4326)`, `rentals`, `rental_tracking`, `payments`, `commission_invoices`, `coupons`, `notifications`, `reviews`, `reports`, và các bảng ride-sharing `trip_*`).
2. **Redis**:
   - **Auth/OTP**: `register:pending:{email}`, `OTP:COOLDOWN:{email}`, `OTP:ATTEMPTS:{email}`, `oauth:pending_missing_email:{provider}:{providerId}`, `oauth:link:pending:{email}`.
   - **Rate Limiting**: `rate:limit:{key}:{identifier}` via Lua script (`RateLimitAspect`).
   - **Double-Booking Prevention**: ZSET `vehicle:slots:{vehicleId}` via Lua script (`VehicleSlotReservationServiceImpl`).
   - **Tracking & GEO**: GEO `vehicle:geo:current` (`LocationTrackingService`) và `evrent:vehicles:locations` (`RedisGeoService`), Hash `vehicle:meta:{vehicleId}`.
   - **Theft Alert State**: Hash `alert:state:{vehicleId}`, String `alert:cooldown:{vehicleId}`.
   - **Pub/Sub**: Channel `vehicle_location_updates` (cùng lúc gắn 2 listener: `RedisMessageSubscriber` và `TheftAlertSubscriber`) và channel `chat_updates` (`ChatRedisSubscriber` - hiện `TripMessageServiceImpl` đã chuyển sang gọi thẳng `SimpMessagingTemplate` nên `chat_updates` không còn publisher).
3. **Nguồn bên ngoài**:
   - **Google & Facebook**: Backend nhận `idToken` hoặc `accessToken` từ client rồi gọi endpoint của Google/Facebook (`OAuthProviderServiceImpl`).
   - **VietQR**: Backend gọi `https://api.vietqr.io/v2/generate` tạo QR cho tiền thuê xe (`VietQRClient`), fallback sang chuỗi tự ghép `VietQRUtils`.
   - **PayOS**: Dùng cho hóa đơn hoa hồng (`CommissionController` + `PayOSService` + `WebhookController`).
   - **Casso**: **Không có integration Casso** trong codebase; chỉ có endpoint webhook chung `/payments/webhook/bank-transfer` nhận `transactionId`, `transferContent`, `amount` kèm header `X-Webhook-Secret`.
   - **OSRM**: Gọi `http://router.project-osrm.org/table/v1/driving/` để lọc bán kính lái xe thực tế.

---

## 3. Danh sách toàn bộ REST Endpoints & STOMP Destinations

### 3.1 REST Endpoints

> **Lưu ý về thứ tự rule trong `SecurityConfig.java`**: Spring Security khớp `requestMatchers` theo thứ tự khai báo từ trên xuống dưới. Vì `.requestMatchers(GET, "/vehicles", "/vehicles/*").permitAll()` (dòng 53) và `.requestMatchers(GET, "/trip-posts/search", "/trip-posts/*").permitAll()` (dòng 81) đặt **trước** rule cụ thể (`/vehicles/me`, `/trip-posts/me`), các route con 1 segment như `/vehicles/me`, `/vehicles/nearby`, `/trip-posts/me` đang bị khớp `permitAll()` ở tầng filter!

| Nhóm | Method | Path | Quyền ở `SecurityConfig` | Quyền bổ sung ở Service/Controller | Rate Limit | Nguồn |
|---|---|---|---|---|---|---|
| **Auth** | `POST` | `/auth/register/phone` | `permitAll` | - | `@RateLimit` (5/60s, IP) | `AuthController:20` |
| **Auth** | `POST` | `/auth/login` | `permitAll` | Kiểm tra password + `emailVerified` | Không | `AuthController:27` |
| **Auth** | `POST` | `/auth/verify-email` | `permitAll` | Kiểm tra OTP Redis | Không | `AuthController:33` |
| **Auth** | `POST` | `/auth/resend-otp` | `permitAll` | Cooldown 60s Redis | Không | `AuthController:39` |
| **Auth** | `POST` | `/auth/forgot-password` | `permitAll` | - | `@RateLimit` (3/60s, IP) | `AuthController:45` |
| **Auth** | `POST` | `/auth/change-password` | `authenticated` | `currentProfileId()` | Không | `AuthController:52` |
| **OAuth** | `POST` | `/auth/oauth/login` | `permitAll` (`/auth/oauth/**`) | - | Không | `OAuthController:24` |
| **OAuth** | `POST` | `/auth/oauth/submit-email` | `permitAll` | - | Không | `OAuthController:30` |
| **OAuth** | `POST` | `/auth/oauth/confirm-link` | `permitAll` | OTP trong Redis | Không | `OAuthController:36` |
| **OAuth** | `POST` | `/auth/oauth/resend-link-otp` | `permitAll` | - | Không | `OAuthController:42` |
| **OAuth** | `GET` | `/auth/oauth/config` | `permitAll` | - | Không | `OAuthController:48` |
| **OAuth** | `GET` | `/auth/oauth/debug-cleanup` | `permitAll` | **Không có auth check** | Không | `OAuthController:57` |
| **Profiles** | `GET` | `/profiles/me` | `authenticated` | `requireSelfOrAdmin` | Không | `ProfileController:24` |
| **Profiles** | `PUT` | `/profiles/me` | `authenticated` | `requireSelfOrAdmin` | Không | `ProfileController:30` |
| **Profiles** | `GET` | `/profiles` | `ROLE_ADMIN` | `requireAdmin` | Không | `ProfileController:37` |
| **Profiles** | `GET` | `/profiles/{id}` | `authenticated` | `requireSelfOrAdmin` | Không | `ProfileController:43` |
| **Profiles** | `PUT` | `/profiles/{id}` | `ROLE_ADMIN` | `requireAdmin` | Không | `ProfileController:49` |
| **Vehicles** | `GET` | `/vehicles` | `permitAll` | - | Không | `VehicleController:24` |
| **Vehicles** | `GET` | `/vehicles/{id}` | `permitAll` | - | Không | `VehicleController:46` |
| **Vehicles** | `GET` | `/vehicles/me` | `permitAll` *(lệch thứ tự với `/vehicles/*`!)* | `requireOwnerOrAdmin` ở service | Không | `VehicleController:52` |
| **Vehicles** | `GET` | `/vehicles/nearby` | `permitAll` *(khớp `/vehicles/*`)* | - | Không | `VehicleController:58` |
| **Vehicles** | `POST` | `/vehicles` | `ROLE_OWNER`, `ROLE_ADMIN` | `requireOwnerOrAdmin` | Không | `VehicleController:69` |
| **Vehicles** | `PUT` | `/vehicles/{id}` | `ROLE_OWNER`, `ROLE_ADMIN` | `ensureVehicleOwnerOrAdmin` | Không | `VehicleController:76` |
| **Vehicles** | `PATCH` | `/vehicles/{id}/status` | `ROLE_OWNER`, `ROLE_ADMIN` | `ensureVehicleOwnerOrAdmin` | Không | `VehicleController:84` |
| **Vehicles** | `PATCH` | `/vehicles/{id}/telemetry` | `ROLE_OWNER`, `ROLE_ADMIN` | `ensureVehicleOwnerOrAdmin` | Không | `VehicleController:92` |
| **Vehicles** | `DELETE` | `/vehicles/{id}` | `ROLE_OWNER`, `ROLE_ADMIN` | `ensureVehicleOwnerOrAdmin` | Không | `VehicleController:101` |
| **Rentals** | `GET` | `/rentals` | `authenticated` | Lọc theo role trong service | Không | `RentalController:28` |
| **Rentals** | `GET` | `/rentals/me` | `authenticated` | `currentProfileId()` | Không | `RentalController:37` |
| **Rentals** | `GET` | `/rentals/owner` | `ROLE_OWNER`, `ROLE_ADMIN` | `requireOwnerOrAdmin` | Không | `RentalController:42` |
| **Rentals** | `GET` | `/rentals/{id}` | `authenticated` | `ensureRentalViewer` | Không | `RentalController:48` |
| **Rentals** | `POST` | `/rentals` | `ROLE_USER`, `ROLE_ADMIN` | `requireUserOrAdmin` | Không | `RentalController:54` |
| **Rentals** | `PUT` | `/rentals/{id}` | `authenticated` | `userId == currentId` hoặc Admin | Không | `RentalController:62` |
| **Rentals** | `POST` | `/rentals/{id}/cancel` | `authenticated` | `userId == currentId` hoặc Admin | Không | `RentalController:70` |
| **Rentals** | `POST` | `/rentals/{id}/approve` | `ROLE_OWNER`, `ROLE_ADMIN` | `ensureRentalOwnerOrAdmin` | Không | `RentalController:78` |
| **Rentals** | `POST` | `/rentals/{id}/reject` | `ROLE_OWNER`, `ROLE_ADMIN` | `ensureRentalOwnerOrAdmin` | Không | `RentalController:86` |
| **Rentals** | `PATCH` | `/rentals/{id}/status` | `ROLE_OWNER`, `ROLE_ADMIN` | `ensureRentalOwnerOrAdmin` | Không | `RentalController:94` |
| **Rentals** | `POST` | `/rentals/{id}/telemetry` | `ROLE_OWNER`, `ROLE_ADMIN` | `ensureRentalOwnerOrAdmin` | Không | `RentalController:102` |
| **Rentals** | `GET` | `/rentals/{id}/tracking` | `authenticated` | `ensureRentalViewer` | Không | `RentalController:113` |
| **Rentals** | `POST` | `/rentals/{id}/payment-done` | `authenticated` | `requireSelfOrAdmin(rental.userId)` | Không | `RentalController:119` |
| **Rentals** | `POST` | `/rentals/{id}/confirm-payment` | `authenticated` (`/rentals/**`) | `requireOwnerOrAdmin` + owner check | Không | `RentalController:125` |
| **Rentals** | `POST` | `/rentals/{id}/return` | `authenticated` | `rental.userId == currentId` | Không | `RentalController:134` |
| **Rentals** | `GET` | `/rentals/vehicle/{vehicleId}/booked-slots` | `permitAll` | - | Không | `RentalController:140` |
| **Payments** | `GET` | `/payments/{id}` | `authenticated` | `ensurePaymentViewer` | Không | `PaymentController:30` |
| **Payments** | `GET` | `/payments/rental/{rentalId}` | `authenticated` | `ensureRentalViewer` | Không | `PaymentController:36` |
| **Payments** | `POST` | `/payments/rental/{rentalId}` | `authenticated` | Renter hoặc Admin | Không | `PaymentController:42` |
| **Payments** | `POST` | `/payments/{id}/confirm` | `ROLE_OWNER`, `ROLE_ADMIN` | `requireVerifiedOwnerOrAdmin` + owner | Không | `PaymentController:50` |
| **Payments** | `POST` | `/payments/webhook/bank-transfer` | `permitAll` | Header `X-Webhook-Secret` *(bỏ qua nếu rỗng!)* | Không | `PaymentController:56` |
| **Payments** | `GET` | `/payments/user/{userId}` | `authenticated` | `requireSelfOrAdmin` | Không | `PaymentController:65` |
| **Payments** | `GET` | `/payments/me` | `authenticated` | `currentProfileId()` | Không | `PaymentController:71` |
| **Webhooks** | `POST` | `/api/webhooks/payos` | `permitAll` | Signature check *(đang cho qua nếu invalid!)* | Không | `WebhookController:30` |
| **Commissions** | `GET` | `/commissions/{id}` | `authenticated` | `invoice.ownerId == currentUserId` | Không | `CommissionController:31` |
| **Coupons** | `GET` | `/coupons` | `authenticated` | - | Không | `CouponController:22` |
| **Coupons** | `GET` | `/coupons/available` | `authenticated` | - | Không | `CouponController:28` |
| **Coupons** | `GET` | `/coupons/validate/{code}` | `authenticated` | - | Không | `CouponController:35` |
| **Coupons** | `POST` | `/coupons` | `ROLE_OWNER`, `ROLE_ADMIN` | `requireVerifiedOwnerOrAdmin` | Không | `CouponController:43` |
| **Tracking** | `POST` | `/tracking/location` | `permitAll` | **Không có xác thực** | Không | `LocationTrackingController:23` |
| **Notifications** | `GET` | `/notifications` | `authenticated` | `currentProfileId()` | Không | `NotificationController:22` |
| **Notifications** | `GET` | `/notifications/unread-count` | `authenticated` | `currentProfileId()` | Không | `NotificationController:29` |
| **Notifications** | `PATCH` | `/notifications/{id}/read` | `authenticated` | Kiểm tra `notification.userId` | Không | `NotificationController:36` |
| **Notifications** | `PATCH` | `/notifications/read-all` | `authenticated` | `currentProfileId()` | Không | `NotificationController:43` |
| **Reports** | `POST` | `/reports` | `authenticated` | `reporterId = currentProfileId()` | Không | `ReportController:23` |
| **Reports** | `GET` | `/reports/me` | `authenticated` | `currentProfileId()` | Không | `ReportController:30` |
| **Reviews** | `GET` | `/reviews/vehicle/{vehicleId}` | `authenticated` | - | Không | `ReviewController:23` |
| **Reviews** | `POST` | `/reviews` | `ROLE_USER`, `ROLE_ADMIN` | Renter của rental hoặc Admin | Không | `ReviewController:29` |
| **Reviews** | `GET` | `/reviews/owner/{ownerId}` | `authenticated` | - | Không | `ReviewController:36` |
| **Reviews** | `GET` | `/reviews/owner/{ownerId}/stats` | `authenticated` | - | Không | `ReviewController:42` |
| **Admin** | `GET` | `/admin/dashboard/stats` | `ROLE_ADMIN` | - | Không | `AdminController:26` |
| **Admin** | `GET` | `/admin/owners/low-rated` | `ROLE_ADMIN` | - | Không | `AdminController:37` |
| **Admin** | `POST` | `/admin/users/{id}/ban` | `ROLE_ADMIN` | - | Không | `AdminController:47` |
| **Admin** | `POST` | `/admin/users/{id}/unban` | `ROLE_ADMIN` | - | Không | `AdminController:55` |
| **Admin** | `GET` | `/admin/reports` | `ROLE_ADMIN` | - | Không | `AdminController:63` |
| **Admin** | `PUT` | `/admin/reports/{id}` | `ROLE_ADMIN` | - | Không | `AdminController:69` |
| **Admin** | `GET` | `/admin/users/frequently-reported` | `ROLE_ADMIN` | - | Không | `AdminController:77` |
| **Admin** | `GET` | `/admin/commissions` | `ROLE_ADMIN` | - | Không | `AdminController:86` |
| **Admin** | `POST` | `/admin/commissions/generate` | `ROLE_ADMIN` | - | Không | `AdminController:96` |
| **Admin** | `POST` | `/admin/commissions/{id}/pay` | `ROLE_ADMIN` | - | Không | `AdminController:110` |
| **Admin** | `GET` | `/admin/revenue/owners` | `ROLE_ADMIN` | - | Không | `AdminController:116` |
| **Trip Posts** | `POST` | `/trip-posts` | `authenticated` | `authorId = currentProfileId()` | Không | `TripPostController:23` |
| **Trip Posts** | `PUT` | `/trip-posts/{id}` | `authenticated` | Author hoặc Admin | Không | `TripPostController:28` |
| **Trip Posts** | `GET` | `/trip-posts/{id}` | `permitAll` | - | Không | `TripPostController:33` |
| **Trip Posts** | `GET` | `/trip-posts/search` | `permitAll` | - | Không | `TripPostController:38` |
| **Trip Posts** | `GET` | `/trip-posts/me` | `permitAll` *(khớp `/trip-posts/*`)* | Lỗi 403/500 nếu anonymous gọi `currentProfileId()` | Không | `TripPostController:48` |
| **Trip Posts** | `PATCH` | `/trip-posts/{id}/cancel` | `authenticated` | Author hoặc Admin | Không | `TripPostController:53` |
| **Trip Bookings** | `POST` | `/trip-bookings/request` | `authenticated` | Không tự đặt bài của mình | Không | `TripBookingController:20` |
| **Trip Bookings** | `POST` | `/trip-bookings/{bookingId}/accept` | `authenticated` | Post author | Không | `TripBookingController:25` |
| **Trip Bookings** | `POST` | `/trip-bookings/{bookingId}/reject` | `authenticated` | Post author | Không | `TripBookingController:32` |
| **Trip Bookings** | `POST` | `/trip-bookings/{bookingId}/cancel` | `authenticated` | Passenger hoặc Post author | Không | `TripBookingController:39` |
| **Trip Bookings** | `GET` | `/trip-bookings/me` | `authenticated` | `currentProfileId()` | Không | `TripBookingController:45` |
| **Trip Bookings** | `GET` | `/trip-bookings/post/{postId}` | `authenticated` | **Không kiểm tra ownership** | Không | `TripBookingController:50` |
| **Trip Chat** | `POST` | `/trip-posts/chat/upload` | `authenticated` | **Không kiểm tra participant** | Không | `TripChatController:25` |
| **Trip Chat** | `GET` | `/trip-posts/chat/conversations` | `authenticated` | `currentProfileId()` | Không | `TripChatController:33` |
| **Trip Chat** | `POST` | `/trip-posts/chat/conversations` | `authenticated` | **Nhận `myUserId` từ query param** | Không | `TripChatController:38` |
| **Trip Chat** | `GET` | `/trip-posts/chat/conversations/{id}/messages` | `authenticated` | **Không kiểm tra participant** | Không | `TripChatController:47` |
| **Trip Chat** | `POST` | `/trip-posts/chat/messages` | `authenticated` | **Không kiểm tra participant** | Không | `TripChatController:52` |
| **Trip Chat** | `PATCH` | `/trip-posts/chat/conversations/{id}/read` | `authenticated` | **Không kiểm tra participant** | Không | `TripChatController:57` |
| **Trip Inter.** | `POST` | `/trip-interactions/posts/{postId}/comments` | `authenticated` | - | Không | `TripInteractionController:26` |
| **Trip Inter.** | `GET` | `/trip-interactions/posts/{postId}/comments` | `authenticated` | - | Không | `TripInteractionController:31` |
| **Trip Inter.** | `DELETE` | `/trip-interactions/comments/{commentId}` | `authenticated` | Author hoặc Admin | Không | `TripInteractionController:36` |
| **Trip Inter.** | `POST` | `/trip-interactions/reviews` | `authenticated` | Thành viên booking COMPLETED | Không | `TripInteractionController:43` |
| **Trip Inter.** | `GET` | `/trip-interactions/users/{userId}/reviews` | `authenticated` | - | Không | `TripInteractionController:48` |
| **Trip Inter.** | `GET` | `/trip-interactions/users/{userId}/rating` | `authenticated` | - | Không | `TripInteractionController:53` |
| **Trip Inter.** | `POST` | `/trip-interactions/reports` | `authenticated` | - | Không | `TripInteractionController:59` |
| **Trip Inter.** | `GET` | `/trip-interactions/reports/me` | `authenticated` | - | Không | `TripInteractionController:64` |
| **Trip Loc.** | `POST` | `/trip-locations/share/{bookingId}` | `authenticated` | Passenger của booking | Không | `TripLocationController:21` |
| **Trip Loc.** | `POST` | `/trip-locations/log/{bookingId}` | `authenticated` | **Không kiểm tra booking/user** | Không | `TripLocationController:26` |
| **Trip Loc.** | `GET` | `/trip-locations/public/{token}` | `permitAll` | Token + `expiresAt` | Không | `TripLocationController:36` |
| **Trip Loc.** | `GET` | `/trip-locations/public/{token}/points` | `permitAll` | Token + `expiresAt` | Không | `TripLocationController:41` |
| **Static** | `GET` | `/uploads/**` | `permitAll` | - | Không | `SecurityConfig:78`, `WebMvcConfig:18` |

### 3.2 STOMP / WebSocket Endpoints & Destinations
- **Handshake Endpoints** (`WebSocketConfig.java:29-36`, `SecurityConfig.java:45-46`):
  - `/ws/tracking` (SockJS, `setAllowedOriginPatterns("*")`, `permitAll`)
  - `/ws/chat` (SockJS, `setAllowedOriginPatterns("*")`, `permitAll`)
- **Broker & App Prefixes** (`WebSocketConfig.java:21-23`):
  - SimpleBroker prefix: `/topic`
  - Application destination prefix: `/app` (hiện **không có** controller nào khai báo `@MessageMapping`).

| STOMP Frame / Destination | Bên gửi / nhận | Kiểm tra phân quyền hiện tại | Nguồn |
|---|---|---|---|
| `CONNECT` (header `Authorization: Bearer ...`) | Client -> Server | Nếu có header `Authorization`: verify JWT + check `banned` (KHÔNG check `emailVerified`). **Nếu KHÔNG gửi header `Authorization`, kết nối vẫn thành công với `Principal = null`!** | `WebSocketAuthInterceptor:33-60` |
| `SUBSCRIBE` `/topic/vehicles` | Server -> Clients (`RedisMessageSubscriber`) | **KHÔNG kiểm tra** ở `ChannelInterceptor` (ai kết nối được đều subscribe nhận tọa độ mọi xe) | `RedisMessageSubscriber:25,34` |
| `SUBSCRIBE` `/topic/owner/{ownerId}/alerts` | Server -> Owner (`TheftAlertSubscriber`) | **KHÔNG kiểm tra** ở `ChannelInterceptor` (IDOR qua STOMP topic) | `TheftAlertSubscriber:161` |
| `SUBSCRIBE` `/topic/chat/{conversationId}` | Server -> Clients (`TripMessageServiceImpl`, `ChatRedisSubscriber`) | **KHÔNG kiểm tra** ở `ChannelInterceptor` (ai cũng nghe lén được hội thoại nếu biết UUID) | `TripMessageServiceImpl:83`, `ChatRedisSubscriber:29` |
| `SUBSCRIBE` `/topic/user/{recipientId}/chat` | Server -> Recipient (`TripMessageServiceImpl`, `ChatRedisSubscriber`) | **KHÔNG kiểm tra** ở `ChannelInterceptor` | `TripMessageServiceImpl:88`, `ChatRedisSubscriber:34` |
| `SEND` `/app/**` | - | Không có `@MessageMapping`; cũng không có kiểm tra `SEND` ở `WebSocketAuthInterceptor` | `WebSocketConfig:23` |

---

## 4. State Machine của đơn thuê (`Rental` và `TripBooking`)

### 4.1 Đơn thuê xe tự lái (`Rental` - `RentalStatus`)
Các giá trị enum trong `RentalStatus.java`: `PENDING_APPROVAL`, `PENDING`, `APPROVED`, `AWAITING_PAYMENT`, `ACTIVE`, `COMPLETED`, `CANCELLED`, `REJECTED`.

```mermaid
stateDiagram-v2
    [*] --> AWAITING_PAYMENT: "POST /rentals (Renter/Admin) - RentalServiceImpl.createRental"
    [*] --> PENDING: "Entity @PrePersist fallback (hiện không dùng ở API)"

    AWAITING_PAYMENT --> PENDING_APPROVAL: "POST /rentals/{id}/payment-done (Renter)"
    AWAITING_PAYMENT --> ACTIVE: "POST /payments/rental/{id} [CASH] hoặc POST /payments/webhook/bank-transfer"
    AWAITING_PAYMENT --> CANCELLED: "POST /rentals/{id}/cancel (Renter) hoặc RentalTimeoutService (>15m)"

    PENDING_APPROVAL --> APPROVED: "POST /rentals/{id}/approve (Owner/Admin) hoặc POST /rentals/{id}/confirm-payment"
    PENDING_APPROVAL --> ACTIVE: "POST /payments/{id}/confirm hoặc [CASH] hoặc Webhook"
    PENDING_APPROVAL --> REJECTED: "POST /rentals/{id}/reject (Owner/Admin)"
    PENDING_APPROVAL --> CANCELLED: "POST /rentals/{id}/cancel (Renter) hoặc RentalTimeoutService (>15m)"

    PENDING --> APPROVED: "POST /rentals/{id}/approve (Owner/Admin)"

    APPROVED --> ACTIVE: "PATCH /rentals/{id}/status?status=ACTIVE hoặc Payment confirm/webhook/CASH"
    APPROVED --> COMPLETED: "POST /rentals/{id}/return (Renter) [!]"

    ACTIVE --> COMPLETED: "PATCH /rentals/{id}/status?status=COMPLETED (Owner/Admin)"

    note right of APPROVED
        Bất thường trong code:
        1) returnVehicle() yêu cầu status == APPROVED thay vì ACTIVE!
        2) confirmPayment() chuyển thẳng -> APPROVED; PaymentServiceImpl chuyển -> ACTIVE.
        3) updateRentalStatus() cho phép Owner nhảy bất kỳ status nào không có state transition guard.
        4) rejectRental() cho phép reject từ mọi trạng thái (kể cả COMPLETED/ACTIVE) và KHÔNG gọi releaseVehicle().
    end note
```

**Chuyển đổi hợp lệ theo nghiệp vụ chuẩn vs Thực tế trong code**:
- **Nghiệp vụ chuẩn**: `AWAITING_PAYMENT` / `PENDING_APPROVAL` -> `APPROVED` (hoặc `ACTIVE` khi thanh toán & giao xe) -> `COMPLETED`; hủy/từ chối trước khi `ACTIVE` -> `CANCELLED` / `REJECTED` (và giải phóng Redis slot).
- **Lỗ hổng chuyển trạng thái trong code hiện tại**:
  1. `RentalServiceImpl.returnVehicle` (`RentalServiceImpl.java:488`) kiểm tra `rental.getStatus() != RentalStatus.APPROVED` -> đơn đang `ACTIVE` (đã thanh toán qua QR/Pay/Cash) **không thể trả xe** qua `/rentals/{id}/return`!
  2. `RentalServiceImpl.updateRentalStatus` (`RentalServiceImpl.java:211-225`) không kiểm tra transition hợp lệ -> Owner có thể đổi đơn `COMPLETED` hoặc `CANCELLED` ngược lại `ACTIVE`.
  3. `RentalServiceImpl.rejectRental` (`RentalServiceImpl.java:200-208`) không kiểm tra trạng thái hiện tại và **không gọi `releaseVehicle(rental)`**, làm kẹt slot trên Redis.
  4. `RentalTimeoutService.cancelExpiredRentals` (`RentalTimeoutService.java:30-50`) hủy đơn quá 15 phút nhưng **không giải phóng Redis slot**.
  5. `RentalServiceImpl.confirmPayment` (`RentalServiceImpl.java:371-390`) không kiểm tra trạng thái hiện tại và set `APPROVED`, khác với `PaymentServiceImpl.confirmPayment`/`handleBankTransferWebhook` set `ACTIVE`.

### 4.2 Đơn đi chung xe (`TripBooking` - `TripBookingStatus`)
Các giá trị enum: `REQUESTED`, `ACCEPTED`, `REJECTED`, `CANCELLED`, `COMPLETED`.

```mermaid
stateDiagram-v2
    [*] --> REQUESTED: "POST /trip-bookings/request (Passenger)"
    REQUESTED --> ACCEPTED: "POST /trip-bookings/{id}/accept (Post Author)"
    REQUESTED --> REJECTED: "POST /trip-bookings/{id}/reject (Post Author)"
    REQUESTED --> CANCELLED: "POST /trip-bookings/{id}/cancel (Passenger/Author)"
    ACCEPTED --> CANCELLED: "POST /trip-bookings/{id}/cancel (hoàn availableSeats)"
    ACCEPTED --> COMPLETED: "(Chưa thấy endpoint chuyển sang COMPLETED trong code!)"
```
*(Lưu ý: Hiện không tìm thấy endpoint/service nào chuyển `TripBooking` sang `COMPLETED`, dẫn đến điều kiện `booking.getStatus() == TripBookingStatus.COMPLETED` ở `TripReviewServiceImpl.java:48` không thể đạt được qua API bình thường).*
