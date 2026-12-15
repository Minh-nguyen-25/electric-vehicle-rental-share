# Kế hoạch khắc phục toàn bộ lỗi audit — EV Rent Backend

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Đóng toàn bộ finding còn mở trong `docs/audit/AUDIT_REPORT.md` cùng 5 finding mới của đợt rà soát ngày 2026-12-10, để backend đủ điều kiện lên production.

**Architecture:** Mỗi finding (hoặc cụm finding cùng file) là một task TDD: viết test đỏ trước, sửa tối thiểu cho xanh, rồi commit riêng với tag `[AUDIT-xxx]` để revert được độc lập. Schema chỉ thay đổi qua migration Flyway `V2…Vn` (mỗi file có rollback tương ứng trong `db/rollback/`). Các giai đoạn đi theo thứ tự rủi ro: nền móng → tiền → quyền truy cập → đặt trùng lịch → dữ liệu/realtime → vận hành.

**Tech Stack:** Java 21, Spring Boot 4.1, Spring Security, JPA/Hibernate Spatial, PostgreSQL + PostGIS, Redis (Lua, Pub/Sub, GEO), STOMP/SockJS, Flyway, JUnit 5 + Testcontainers, React/Vite (frontend).

**Spec:** `docs/audit/AUDIT_REPORT.md` (mã finding), `docs/audit/FIX_PLAN.md` mục 3 (các quyết định thiết kế), cùng mục "Phát hiện mới" (NEW-1…NEW-5) ở dưới.

## Global Constraints

- Nhánh làm việc: `audit-fixes`. Một finding một commit, message dạng `fix(<module>): <mô tả> [AUDIT-<ID>]`, kết thúc bằng dòng `Co-Authored-By` theo quy ước repo.
- Không sửa `V1__baseline_schema.sql`. Số version migration theo đúng thứ tự thực hiện task (V2 Task 1.2, V3 Task 1.6, V4 Task 2.6, V5 Task 2.7, V6 Task 3.1, V7 Task 3.4, V8 Task 3.5, V9 Task 4.2, V10 Task 4.4); nếu đổi thứ tự task thì đánh lại số trước khi commit. Mọi thay đổi schema là file mới `src/main/resources/db/migration/V<n>__<tên>.sql` kèm `src/main/resources/db/rollback/R<n>__<tên>.sql`.
- Test tích hợp kế thừa `evrent.support.AbstractIntegrationTest` và dùng `TestAuthHelper` / `TestDataFactory` / `ConcurrentTestRunner`. Chạy test cần Docker.
- Không thêm dependency mới ngoài các dependency đã được duyệt ở mục "Quyết định thiết kế" bên dưới.
- Mã lỗi HTTP thống nhất: 400 dữ liệu sai, 401 chưa xác thực / chữ ký sai, 403 không có quyền, 404 không tồn tại, 409 xung đột trạng thái/đồng thời, 429 rate limit, 503 phụ thuộc hạ tầng lỗi khi đã chọn fail-closed.
- Thông báo lỗi trả cho client bằng tiếng Việt, không chứa `ex.getMessage()` của exception hạ tầng.
- Múi giờ nghiệp vụ: `Asia/Ho_Chi_Minh`. Mọi phép đổi `LocalDateTime` → epoch phải dùng `ZoneId.of("Asia/Ho_Chi_Minh")`.
- Lệnh test chuẩn: `./mvnw -q test -Dtest=<TênClass>` cho từng task, `./mvnw -q verify` trước khi kết thúc mỗi giai đoạn.

## Quyết định thiết kế (mặc định đã chọn — cần chủ dự án xác nhận trước Giai đoạn 1)

| # | Vấn đề | Lựa chọn trong kế hoạch này |
|---|---|---|
| D1 | JWT library | Giữ HMAC tự viết, nhưng parse bằng Jackson `ObjectMapper` và kiểm tra `alg`; **không** thêm `jjwt` |
| D2 | Khóa phân tán cho scheduler | Tự viết `RedisJobLock` bằng `SET NX PX` (không thêm ShedLock) |
| D3 | Chống đặt trùng | PostgreSQL `EXCLUDE USING gist` là nguồn sự thật, Redis Lua là lớp chặn nhanh |
| D4 | Rate limit khi Redis lỗi | Hybrid: `/auth/*`, `/payments/*` fail-closed (503); còn lại fail-open + log ERROR |
| D5 | Cảnh báo trộm | Giữ Redis Pub/Sub + khóa `SET NX` theo xe + lưu `Notification` trước khi đẩy STOMP |
| D6 | Kênh vị trí xe | `/topic/vehicles/{vehicleId}`; kênh chung `/topic/vehicles` chỉ cho ADMIN |
| D7 | JWT TTL | Access token 24h + cột `profiles.token_version` để thu hồi; chưa làm refresh token |
| D8 | Giá thuê | Tối thiểu 60 phút; phần lẻ làm tròn **lên** theo giờ; tiền giờ trong 1 ngày không vượt `dailyRate` |
| D9 | Luồng trạng thái đơn thuê | Xem bảng ở Task 1.3 |
| D10 | Hạn duyệt / hạn thanh toán | `PENDING_APPROVAL` hết hạn sau 24h hoặc khi tới `startTime` (cái nào sớm hơn); `AWAITING_PAYMENT` hết hạn 15 phút kể từ `awaiting_payment_since` |
| D11 | Healthcheck | Thêm `spring-boot-starter-actuator` (dependency mới duy nhất) |

## Phát hiện mới (chưa có trong AUDIT_REPORT)

- **NEW-1** `AuthorizationIdorTest` dùng enum không tồn tại (`TripPostType.OFFER_RIDE`, `TripVehicleType.CAR`) làm cả bộ test không compile.
- **NEW-2** `MockTelemetryService` gán `SecurityContext` ADMIN giả rồi không xoá; scheduler chỉ có 1 thread nên quyền ADMIN rò sang các job khác. Service bật mặc định (`matchIfMissing = true`).
- **NEW-3** `RentalTimeoutService` huỷ cả đơn `PENDING_APPROVAL` sau 15 phút.
- **NEW-4** `JwtAuthenticationFilter:43` ghép `banReason` vào JSON không escape (trùng một phần AUTH-14).
- **NEW-5** Secrets thật (JWT, Mailtrap, PayOS) vẫn còn trong commit `5324215` trên `origin/main`; thư mục rác (`docs/video/**/.venv`, `build/`) nằm trong working tree.

## Review Focus

1. **Webhook gửi lại (retry) nhiều lần cho cùng một giao dịch** → chỉ xử lý một lần, các lần sau trả 200 không đổi gì. Test: `bankWebhookReplayIsIdempotent` (Task 1.2), `payosWebhookReplayIsIdempotent` (Task 1.1).
2. **Tiền về sau khi đơn đã bị huỷ do hết hạn** → không kích hoạt lại đơn, payment chuyển `REFUND_REQUIRED` và báo admin. Test: `lateBankTransferOnCancelledRentalMarksRefundRequired` (Task 1.2).
3. **Hai người đặt cùng một xe ở cùng thời điểm khi Redis vừa restart (key rỗng)** → đúng một đơn thành công. Test: `concurrentBookingAfterRedisFlushAllowsExactlyOne` (Task 3.3).
4. **Đơn thuê nhiều ngày đã bắt đầu từ hôm trước** → vẫn chặn đơn mới chồng lịch. Test: `multiDayRentalStartedYesterdayStillBlocksOverlap` (Task 3.2).
5. **Token cũ sau khi đổi mật khẩu hoặc bị ban, dùng qua cả HTTP lẫn WebSocket** → bị từ chối. Test: `tokenIssuedBeforePasswordChangeIsRejected` (Task 2.7), `stompConnectWithRevokedTokenIsRejected` (Task 2.4).

---

## Giai đoạn 0 — Nền móng (làm trước, chặn mọi việc khác)

### Task 0.1: Sửa bộ test không compile [NEW-1]

**Files:**
- Modify: `src/test/java/evrent/auth/AuthorizationIdorTest.java:63,67`

- [ ] **Step 1:** Đổi `TripPostType.OFFER_RIDE` → `TripPostType.DRIVER_OFFER`, `TripVehicleType.CAR` → `TripVehicleType.XE_DIEN_4_CHO`.
- [ ] **Step 2:** Chạy `./mvnw -q test-compile`. Expected: BUILD SUCCESS.
- [ ] **Step 3:** Chạy `./mvnw -q test -Dtest=AuthorizationIdorTest`. Expected: FAIL ở các assertion 403 (lỗi AUTH-06/AUTH-10 chưa sửa). Đây là test đỏ của Task 2.1 và 2.2 — **chưa commit** file này, nó được commit cùng Task 2.1.
- [ ] **Step 4:** Chạy toàn bộ test còn lại: `./mvnw -q test -Dtest='!AuthorizationIdorTest'`. Expected: PASS (xác nhận 12 bản sửa trước vẫn xanh).

### Task 0.2: Chặn khởi động khi thiếu hoặc dùng secret mặc định [NEW-5, AUTH-07 một phần, PAY-02 một phần]

**Files:**
- Create: `src/main/java/evrent/config/StartupSecretsValidator.java`
- Modify: `src/main/resources/application.properties` (xoá mặc định `change-me-in-production`, để `${JWT_SECRET}` không default), `src/main/java/evrent/security/JwtService.java:23` (bỏ default trong `@Value`)
- Test: `src/test/java/evrent/config/StartupSecretsValidatorTest.java`

**Interfaces:**
- Produces: `StartupSecretsValidator implements ApplicationListener<ApplicationEnvironmentPreparedEvent>` hoặc `@PostConstruct void validate()`; ném `IllegalStateException` với message nêu tên biến thiếu.

- [ ] **Step 1: Viết test đỏ** (unit test, dựng `MockEnvironment`):
  - `rejectsMissingJwtSecret`: không có `app.jwt.secret` → `IllegalStateException` chứa `"JWT_SECRET"`.
  - `rejectsShortJwtSecret`: secret 31 byte → ném lỗi.
  - `rejectsKnownDefaultSecrets`: `change-me-in-production`, `change-this-secret-to-a-long-random-value-before-production` → ném lỗi.
  - `requiresWebhookSecretsInProd`: profile `prod`, `app.bank-transfer.webhook-secret` rỗng hoặc `payos.checksum-key` rỗng → ném lỗi.
  - `acceptsValidConfig`: secret 32+ byte, profile `dev`, webhook secret rỗng → không ném.
- [ ] **Step 2:** `./mvnw -q test -Dtest=StartupSecretsValidatorTest` → FAIL (class chưa có).
- [ ] **Step 3:** Cài đặt validator; ngưỡng tối thiểu 32 byte UTF-8.
- [ ] **Step 4:** Chạy lại test → PASS; chạy `SmokeIntegrationTest` → PASS (test profile đã có secret 50 byte).
- [ ] **Step 5:** Cập nhật `.env.example`: ghi chú `JWT_SECRET` bắt buộc ≥ 32 ký tự ngẫu nhiên (gợi ý `openssl rand -base64 48`).
- [ ] **Step 6:** Commit `fix(config): fail fast on missing or default secrets [AUDIT-NEW-5]`.

### Task 0.3: Runbook xoay vòng secrets đã lộ [NEW-5] — **chủ dự án tự làm**

Không phải code. Ghi lại vào `docs/audit/SECRET_ROTATION.md` và tick khi xong:

- [ ] Tạo lại PayOS `client-id` / `api-key` / `checksum-key` trên trang quản trị PayOS; vô hiệu hoá bộ cũ.
- [ ] Đổi mật khẩu / tạo lại credentials Mailtrap.
- [ ] Sinh `JWT_SECRET` mới (mọi token cũ sẽ mất hiệu lực — chấp nhận được).
- [ ] Quyết định có viết lại lịch sử git không: nếu repo GitHub public, dùng `git filter-repo --path .env.example --path ClearDb.java --path ClearDb.class --path dump.rdb --invert-paths` trên bản clone rồi force-push (cần thống nhất với mọi người đang clone). Dù có viết lại hay không, **xoay vòng key là bắt buộc**.
- [ ] Bật GitHub secret scanning / push protection cho repo.

### Task 0.4: Dọn repo và mở rộng RepositoryHygieneTest [NEW-5]

**Files:**
- Modify: `.gitignore` (thêm `docs/video/**/.venv/`, `docs/video/**/build/`, `*.orig`, `frontend/test_routes.py` nếu không dùng)
- Delete (git rm): `EVRENT/`, `test-api.js`, `test-auth.js`, `test-auth-token.js`, `test-get-vehicles.js`, `HELP.md`, `frontend/src/services/stompService.js.orig` (nếu đang tracked)
- Modify: `src/test/java/evrent/security/RepositoryHygieneTest.java`

- [ ] **Step 1:** Thêm test `noScratchOrBackupFilesTracked`: `git ls-files` không chứa file khớp `\.orig$`, `^EVRENT/`, `^test-.*\.js$`, `\.venv/`.
- [ ] **Step 2:** Chạy → FAIL.
- [ ] **Step 3:** `git rm` các file trên, cập nhật `.gitignore`.
- [ ] **Step 4:** Chạy → PASS.
- [ ] **Step 5:** Commit `chore(repo): remove scratch files and ignore local video build [AUDIT-NEW-5]`.

### Task 0.5: CI chạy test có Docker [OPS-02 hoàn thiện]

**Files:**
- Create: `.github/workflows/ci.yml`

- [ ] **Step 1:** Workflow trên `ubuntu-latest`, JDK 21 (temurin), cache Maven, chạy `./mvnw -B verify`. Trigger: `pull_request` và `push` vào `main`, `audit-fixes`.
- [ ] **Step 2:** Push nhánh (cần chủ dự án đồng ý), xác nhận job xanh trên GitHub Actions.
- [ ] **Step 3:** Commit `ci: run maven verify with testcontainers on PRs [AUDIT-OPS-02]`.

---

## Giai đoạn 1 — Thanh toán và luồng đơn thuê

### Task 1.1: Webhook PayOS — xác thực chữ ký bắt buộc và idempotent [PAY-01]

**Files:**
- Create: `src/main/java/evrent/integration/payos/PayOSSignatureVerifier.java`
- Modify: `src/main/java/evrent/controller/WebhookController.java`
- Test: `src/test/java/evrent/payment/PayOSWebhookTest.java`

**Interfaces:**
- Produces: `PayOSSignatureVerifier.sign(Map<String,Object> data): String` và `verify(Map<String,Object> data, String signature): boolean` (so sánh bằng `MessageDigest.isEqual`).

Thuật toán ký theo tài liệu PayOS: sắp xếp key tăng dần, nối `key=value` bằng `&`; giá trị `null` hoặc chuỗi `"null"`/`"undefined"` → chuỗi rỗng (giữ key, không bỏ); mảng/object → JSON đã sort key; HMAC-SHA256 hex thường với `checksum-key`.

- [ ] **Step 1: Test đỏ** (gửi webhook qua `mockMvc`, chữ ký tính bằng `checksum-key` trong `application-test.properties`):
  - `invalidSignatureIsRejectedAndInvoiceStaysUnpaid`: chữ ký sai → HTTP 200 body `success=false`, invoice vẫn `UNPAID`.
  - `missingSignatureIsRejected`.
  - `validSignatureWithNullFieldsMarksInvoicePaid`: `data.counterAccountName = null` vẫn xác thực đúng → invoice `PAID`, `paidAt != null`.
  - `amountLessThanInvoiceDoesNotMarkPaid`.
  - `payosWebhookReplayIsIdempotent`: gửi 2 lần → đúng 1 `Notification` loại `COMMISSION_PAID`.
- [ ] **Step 2:** Chạy → FAIL ở test chữ ký sai.
- [ ] **Step 3:** Cài đặt verifier, controller trả `success=false` (không xử lý) khi verify thất bại; log ở mức WARN không in payload đầy đủ (chỉ `orderCode`).
- [ ] **Step 4:** Chạy → PASS.
- [ ] **Step 5:** Commit `fix(payment): enforce PayOS webhook signature [AUDIT-PAY-01]`.

### Task 1.2: Webhook chuyển khoản — fail-closed, idempotent, xử lý tiền về muộn [PAY-02, PAY-04]

**Files:**
- Create: `src/main/resources/db/migration/V2__payment_idempotency.sql` (+ `db/rollback/R2__payment_idempotency.sql`)
- Modify: `src/main/java/evrent/controller/PaymentController.java:77-86`, `src/main/java/evrent/service/impl/PaymentServiceImpl.java:158-182`, `src/main/java/evrent/enums/PaymentStatus.java`
- Test: `src/test/java/evrent/payment/BankTransferWebhookTest.java`

**Interfaces:**
- Produces: `PaymentStatus.REFUND_REQUIRED`; `UNIQUE (transaction_id)` trên `payments` (partial `WHERE transaction_id IS NOT NULL`).

- [ ] **Step 1: Test đỏ:**
  - `blankSecretConfigRejectsAllWebhooks`: chạy với `@TestPropertySource(properties="app.bank-transfer.webhook-secret=")` → 401 kể cả khi header rỗng.
  - `wrongSecretReturns401`.
  - `bankWebhookReplayIsIdempotent`: cùng `transactionId` gửi 2 lần → lần 2 trả 200, `paidAt` không đổi, chỉ 1 dòng payment `COMPLETED`.
  - `lateBankTransferOnCancelledRentalMarksRefundRequired`: rental `CANCELLED` → payment `REFUND_REQUIRED`, rental vẫn `CANCELLED`, có `Notification` cho mọi ADMIN loại `PAYMENT_REFUND_REQUIRED`.
  - `amountMismatchReturns400AndDoesNotComplete`.
- [ ] **Step 2:** Chạy → FAIL.
- [ ] **Step 3:** Migration V2: pre-check trùng `transaction_id` (khối `DO $$ … RAISE EXCEPTION` nếu có trùng), sau đó tạo unique index. `verifyWebhookSecret` ném `BadCredentialsException`/401 khi secret cấu hình rỗng. Service: nếu payment đã `COMPLETED` với cùng `transactionId` → trả nguyên; nếu rental không ở `AWAITING_PAYMENT` → `REFUND_REQUIRED`; đổi trạng thái rental qua `RentalStateMachine` (Task 1.3).
- [ ] **Step 4:** Chạy → PASS. Chạy `FlywayAndSchemaValidationTest` → PASS.
- [ ] **Step 5:** Commit `fix(payment): fail-closed bank webhook with idempotency and late-payment handling [AUDIT-PAY-02][AUDIT-PAY-04]`.

> Thứ tự: Task 1.3 phải xong trước Step 3 của Task 1.2 (dùng `RentalStateMachine`). Có thể làm 1.3 trước 1.2.

### Task 1.3: Máy trạng thái đơn thuê [PAY-03, OPS-06]

**Files:**
- Create: `src/main/java/evrent/domain/RentalStateMachine.java`
- Modify: `src/main/java/evrent/service/impl/RentalServiceImpl.java` (`createRental`, `approveRental`, `rejectRental`, `updateRentalStatus`, `returnVehicle`, hủy đơn), `src/main/java/evrent/service/impl/PaymentServiceImpl.java` (`createPaymentForRental`, `confirmPayment`), `src/main/java/evrent/controller/RentalController.java` (message phản hồi)
- Test: `src/test/java/evrent/rental/RentalStateMachineTest.java` (unit), `src/test/java/evrent/rental/RentalFlowIntegrationTest.java`

**Interfaces:**
- Produces: `RentalStateMachine.assertTransition(RentalStatus from, RentalStatus to): void` (ném `ConflictException` → 409), `RentalStateMachine.canTransition(from, to): boolean`.
- Produces: `evrent.exception.ConflictException extends RuntimeException`, được `GlobalExceptionHandler` map 409.

Bảng chuyển trạng thái hợp lệ (D9). `PENDING` cũ coi như `PENDING_APPROVAL`; migration không cần vì cột là VARCHAR — thêm `UPDATE rentals SET status='PENDING_APPROVAL' WHERE status='PENDING'` vào V6 (Task 3.1).

| Từ | Đến | Ai / sự kiện |
|---|---|---|
| (mới) | `PENDING_APPROVAL` | renter tạo đơn |
| `PENDING_APPROVAL` | `APPROVED` | owner duyệt |
| `PENDING_APPROVAL` | `REJECTED` | owner từ chối |
| `PENDING_APPROVAL`, `APPROVED`, `AWAITING_PAYMENT` | `CANCELLED` | renter huỷ / hết hạn |
| `APPROVED` | `AWAITING_PAYMENT` | renter chọn chuyển khoản/QR |
| `APPROVED` | `ACTIVE` | owner xác nhận đã nhận tiền mặt khi giao xe (`POST /payments/{id}/confirm`) |
| `AWAITING_PAYMENT` | `ACTIVE` | webhook hợp lệ, hoặc owner xác nhận thủ công |
| `ACTIVE` | `COMPLETED` | renter trả xe hoặc owner kết thúc |

- [ ] **Step 1: Unit test đỏ** `RentalStateMachineTest`: parameterized test toàn bộ cặp (from,to) — đúng 9 cặp ở bảng hợp lệ, mọi cặp khác ném `ConflictException`. Ví dụ bắt buộc có: `COMPLETED→ACTIVE` bị từ chối, `PENDING_APPROVAL→ACTIVE` bị từ chối.
- [ ] **Step 2: Integration test đỏ** `RentalFlowIntegrationTest`:
  - `createdRentalStartsPendingApproval`.
  - `cashPaymentDoesNotActivateRental`: chọn `CASH` khi `APPROVED` → rental vẫn `APPROVED`, payment `PENDING`, xe không `RENTED`.
  - `cashPaymentOnPendingApprovalIsRejected` → 409.
  - `ownerConfirmsCashActivatesRental`.
  - `ownerCannotSetCompletedRentalBackToActive` qua `PATCH /rentals/{id}/status` → 409.
  - `returnVehicleWorksForActiveRental`: `ACTIVE` → `COMPLETED`, `lateFee` tính đúng.
  - `returnVehicleOnApprovedRentalIsRejected` → 409.
- [ ] **Step 3:** Chạy → FAIL.
- [ ] **Step 4:** Cài đặt state machine và gọi `assertTransition` ở mọi chỗ gán `setStatus` của `Rental` (grep `setStatus(RentalStatus.` để chắc không sót, kể cả `RentalTimeoutService`, `PaymentServiceImpl`, `MockTelemetryService`).
- [ ] **Step 5:** Chạy hai class test → PASS; chạy toàn bộ `./mvnw -q test` → PASS.
- [ ] **Step 6:** Commit `fix(rental): enforce rental state machine and remove CASH auto-activation [AUDIT-PAY-03][AUDIT-OPS-06]`.

### Task 1.4: Tính giá thuê đúng [DBK-06, PAY-07]

**Files:**
- Create: `src/main/java/evrent/domain/RentalPricing.java`
- Modify: `src/main/java/evrent/service/impl/RentalServiceImpl.java:304-313` (và các chỗ gọi tại dòng ~138, ~438), `src/main/java/evrent/dto/CreateRentalRequest.java` (không đổi field)
- Test: `src/test/java/evrent/rental/RentalPricingTest.java`

**Interfaces:**
- Produces: `RentalPricing.MIN_RENTAL_MINUTES = 60`; `static long baseAmount(long hourlyRate, long dailyRate, LocalDateTime start, LocalDateTime end)`; `static long deposit(long finalAmount)` = 20% làm tròn `RoundingMode.HALF_UP` qua `BigDecimal`.

Quy tắc (D8): `minutes < 60` → `BadRequestException("Thời gian thuê tối thiểu là 60 phút.")`; `days = minutes / 1440`; `remHours = ceil((minutes % 1440) / 60.0)`; `amount = days*dailyRate + min(remHours*hourlyRate, dailyRate)`.

- [ ] **Step 1: Test đỏ** với `hourlyRate=50_000`, `dailyRate=300_000`:
  - 59 phút → ném `BadRequestException`.
  - 60 phút → `50_000`.
  - 61 phút → `100_000`.
  - 7 giờ → `300_000` (cap theo ngày, không phải 350_000).
  - 1 ngày 30 phút → `350_000`.
  - `deposit(333_333)` → `66_667`.
- [ ] **Step 2:** Chạy → FAIL. **Step 3:** Cài đặt, thay `calculateRentalAmount` cũ. **Step 4:** Chạy → PASS.
- [ ] **Step 5:** Commit `fix(rental): enforce 60-minute minimum and ceil hourly pricing [AUDIT-DBK-06][AUDIT-PAY-07]`.

### Task 1.5: VietQR fallback hợp lệ và không hardcode ngân hàng [PAY-05]

**Files:**
- Create: `src/main/java/evrent/integration/vietqr/VietQrPayloadBuilder.java`
- Delete: `src/main/java/evrent/util/VietQRUtils.java`
- Modify: `src/main/java/evrent/integration/VietQRClient.java:58-60`, `PaymentServiceImpl.createPaymentForRental`
- Test: `src/test/java/evrent/payment/VietQrPayloadBuilderTest.java`

**Interfaces:**
- Produces: `VietQrPayloadBuilder.build(String bankBin, String accountNo, long amount, String addInfo): String` — chuỗi EMVCo TLV, độ dài 2 chữ số chính xác cho từng field, kết thúc `6304` + CRC16-CCITT (poly `0x1021`, init `0xFFFF`) in hoa 4 ký tự hex.

- [ ] **Step 1: Test đỏ:**
  - `crc16MatchesKnownVector`: `crc16("123456789")` == `"29B1"`.
  - `payloadHasCorrectLengths`: parse TLV toàn bộ chuỗi trả về không lỗi; tag `54` = `"150000"`; tag `62.08` = `addInfo`.
  - `ownerWithoutBankInfoIsRejected`: owner thiếu `bankAccountNumber` hoặc `bankName` → `BadRequestException("Chủ xe chưa cập nhật thông tin ngân hàng.")`.
- [ ] **Step 2–4:** FAIL → cài đặt (map `bankName` → BIN qua bảng tĩnh trong builder hoặc cột `profiles.bank_bin` nếu đã có; nếu không map được thì ném lỗi chứ không dùng số tài khoản mặc định) → PASS.
- [ ] **Step 5:** Commit `fix(payment): generate valid EMVCo VietQR payload with CRC16 [AUDIT-PAY-05]`.

### Task 1.6: orderCode, timeout HTTP, URL redirect [PAY-06]

**Files:**
- Create: `src/main/resources/db/migration/V3__order_code_sequence.sql` (`CREATE SEQUENCE payos_order_code_seq START 100000`) + rollback
- Create: `src/main/java/evrent/config/HttpClientConfig.java` — bean `RestClient` (hoặc `RestTemplate`) connect timeout 3s, read timeout 10s
- Modify: `src/main/java/evrent/service/PayOSService.java` (dùng bean, bỏ `amount.intValue()` → kiểm tra `amount <= Integer.MAX_VALUE` rồi mới gửi), `CommissionServiceImpl.java:64-66` (orderCode lấy từ sequence), `CommissionController.java:47-63` (redirect lấy từ `app.frontend.base-url`), `RoutingService.java`, `VietQRClient.java`, `OAuthProviderServiceImpl.java` (dùng chung bean)
- Modify: `RentalServiceImpl.java:383-386` — bỏ kiểm tra `orderCode` = 8 ký tự đầu `rentalId`
- Test: `src/test/java/evrent/payment/PayOSServiceTest.java`

- [ ] **Step 1: Test đỏ:** `orderCodesAreUniqueUnderConcurrency` (`ConcurrentTestRunner` 50 luồng tạo invoice → 50 orderCode khác nhau); `payosTimeoutSurfacesAs503` (MockRestServiceServer trả chậm/timeout → `ServiceUnavailableException` → 503); `amountOverflowRejected`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(payment): sequence-based order codes, HTTP timeouts, configurable redirect [AUDIT-PAY-06]`.

---

## Giai đoạn 2 — Quyền truy cập, WebSocket, JWT, rate limit

### Task 2.1: IDOR chat [AUTH-06]

**Files:**
- Modify: `src/main/java/evrent/controller/TripChatController.java` (bỏ `@RequestParam myUserId`), `service/TripConversationService.java`, `service/impl/TripConversationServiceImpl.java`, `service/impl/TripMessageServiceImpl.java`, `service/impl/FileUploadServiceImpl.java`
- Test: `src/test/java/evrent/auth/AuthorizationIdorTest.java` (đã sửa ở Task 0.1)

**Interfaces:**
- Produces: `TripConversationService.requireParticipant(UUID conversationId): TripConversation` — lấy user hiện tại từ `SecurityUtils`, ném `AccessDeniedException` nếu không phải participant (ADMIN được phép đọc). Dùng lại ở Task 2.3 và Task 2.5.

- [ ] **Step 1:** Bổ sung vào `AuthorizationIdorTest` (nếu chưa có): `getMessagesByNonParticipantReturns403`, `sendMessageByNonParticipantReturns403`, `markAsReadByNonParticipantReturns403`, `uploadByNonParticipantReturns403`, `createConversationIgnoresSpoofedMyUserId` (participant1 luôn là user hiện tại), `createConversationRequiresOneParticipantToBePostAuthor` → 400, `cannotCreateConversationWithSelf` → 400.
- [ ] **Step 2:** Chạy → FAIL. **Step 3:** Cài đặt. **Step 4:** Chạy → PASS.
- [ ] **Step 5:** Commit `fix(chat): enforce conversation participant authorization [AUDIT-AUTH-06]` (kèm file test).

### Task 2.2: IDOR đặt chỗ và vị trí chuyến đi [AUTH-10]

**Files:**
- Modify: `service/impl/TripBookingServiceImpl.java:244-248` (`getPostBookings`), `service/impl/TripLocationServiceImpl.java` (`logLocation`, `generateShareLink`)
- Test: `AuthorizationIdorTest`

- [ ] **Step 1: Test đỏ:** `getPostBookingsByNonAuthorReturns403`; `logLocationByUnrelatedUserReturns403`; `logLocationOnNonAcceptedBookingReturns409`; `generateShareLinkByUnrelatedUserReturns403`; `logLocationRejectsOutOfRangeCoordinates` (lat 91 → 400).
- [ ] **Step 2–4:** FAIL → cài đặt (author của post hoặc passenger của booking, booking `ACCEPTED`) → PASS.
- [ ] **Step 5:** Commit `fix(trip): authorize booking listing and location logging [AUDIT-AUTH-10]`.

### Task 2.3: Upload an toàn và phục vụ media có kiểm tra quyền [AUTH-13]

**Files:**
- Modify: `service/impl/FileUploadServiceImpl.java`, `config/WebMvcConfig.java` (xoá mapping `/uploads/**`), `config/SecurityConfig.java` (xoá `GET /uploads/**` permitAll), `application.properties` (`spring.servlet.multipart.max-file-size=10MB`, `max-request-size=10MB`, `app.upload.dir=${UPLOAD_DIR:uploads}`)
- Create: endpoint `GET /trip-posts/chat/media/{conversationId}/{fileName}` trong `TripChatController`
- Test: `src/test/java/evrent/chat/ChatMediaTest.java`

**Interfaces:**
- Consumes: `TripConversationService.requireParticipant` (Task 2.1).
- Produces: URL trả về dạng `/trip-posts/chat/media/{conversationId}/{uuid}.{ext}`.

Whitelist theo magic bytes (không tin `Content-Type` client): JPEG `FF D8 FF`, PNG `89 50 4E 47`, WEBP `RIFF....WEBP`, MP4 `....ftyp`. Đuôi file lưu theo loại phát hiện được, không theo tên gốc.

- [ ] **Step 1: Test đỏ:** `htmlUploadRejected` (file `.html` → 400); `pngWithHtmlExtensionStoredAsPng`; `oversizeFileRejected` (11MB → 413/400); `mediaDownloadByNonParticipantReturns403`; `mediaDownloadSetsNosniffAndContentType` (header `X-Content-Type-Options: nosniff`); `oldPublicUploadsPathReturns404Or401`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(upload): whitelist media types and serve chat files with authorization [AUDIT-AUTH-13]`.

### Task 2.4: WebSocket CONNECT bắt buộc xác thực, giới hạn origin [WS-01, WS-05]

**Files:**
- Modify: `config/WebSocketAuthInterceptor.java`, `config/WebSocketConfig.java`
- Test: `src/test/java/evrent/ws/StompAuthTest.java` (dùng `WebSocketStompClient` + `SockJsClient` tới `localhost:{port}`)

**Interfaces:**
- Consumes: kiểm tra `token_version` từ Task 2.7 (nếu Task 2.7 chưa xong, test `stompConnectWithRevokedTokenIsRejected` được thêm ở Task 2.7).
- Produces: `WebSocketAuthInterceptor` đặt `accessor.setUser(Authentication)` với principal là `Profile`.

- [ ] **Step 1: Test đỏ:** `connectWithoutTokenIsRejected`; `connectWithInvalidTokenIsRejected`; `connectWithBannedUserIsRejected`; `connectWithUnverifiedEmailIsRejected`; `handshakeFromDisallowedOriginIsRejected` (Origin `https://evil.example` → 403); `connectWithValidTokenSucceeds`.
- [ ] **Step 2–4:** FAIL → cài đặt (thiếu header `Authorization` → `MessageDeliveryException`; `setAllowedOriginPatterns` lấy từ `app.cors.allowed-origins`; `setMessageSizeLimit(64 * 1024)`, `setSendBufferSizeLimit(512 * 1024)`) → PASS.
- [ ] **Step 5:** Commit `fix(ws): require JWT on STOMP CONNECT and restrict origins [AUDIT-WS-01][AUDIT-WS-05]`.

### Task 2.5: Phân quyền SUBSCRIBE/SEND trên STOMP [WS-02]

**Files:**
- Create: `src/main/java/evrent/config/StompDestinationAuthorizer.java`
- Modify: `config/WebSocketAuthInterceptor.java` (gọi authorizer cho `SUBSCRIBE` và `SEND`), `service/RedisMessageSubscriber.java:25,34` (đẩy sang `/topic/vehicles/{vehicleId}`), `frontend/src/services/stompService.js`, `frontend/src/hooks/useVehicleTracking.js`
- Test: `src/test/java/evrent/ws/StompSubscriptionAuthorizationTest.java`

**Interfaces:**
- Consumes: `TripConversationService.requireParticipant`-tương đương dạng boolean: thêm `TripConversationService.isParticipant(UUID conversationId, UUID userId): boolean`.
- Produces: `StompDestinationAuthorizer.canSubscribe(Profile user, String destination): boolean`.

Quy tắc (D6), mặc định **từ chối**:

| Destination | Được phép |
|---|---|
| `/topic/chat/{conversationId}` | participant hoặc ADMIN |
| `/topic/user/{userId}/**` | chính `userId` |
| `/topic/owner/{ownerId}/alerts` | chính `ownerId` hoặc ADMIN |
| `/topic/vehicles/{vehicleId}` | owner của xe, renter có đơn `ACTIVE` của xe, hoặc ADMIN |
| `/topic/vehicles` | chỉ ADMIN |
| `SEND /app/**` | user đã CONNECT hợp lệ |

- [ ] **Step 1: Test đỏ:** mỗi dòng bảng có 1 test cho phép và 1 test từ chối (ví dụ `strangerCannotSubscribeToOtherUsersChat`, `renterWithoutActiveRentalCannotSubscribeToVehicle`, `nonAdminCannotSubscribeGlobalVehicleTopic`, `unknownDestinationIsDenied`).
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Sửa frontend sang topic theo xe, chạy `npm run build` trong `frontend/` → thành công.
- [ ] **Step 6:** Commit `fix(ws): authorize STOMP subscriptions per destination [AUDIT-WS-02]`.

### Task 2.6: Xác thực thiết bị gửi GPS [WS-03]

**Files:**
- Create: `src/main/resources/db/migration/V4__vehicle_device_token.sql` (`ALTER TABLE vehicles ADD COLUMN device_token_hash VARCHAR(64)`) + rollback
- Modify: `config/SecurityConfig.java:48` (bỏ `permitAll` cho `/tracking/location`; thêm filter riêng), `controller/LocationTrackingController.java`, `controller/VehicleController.java` (thêm `POST /vehicles/{id}/device-token`), `dto/LocationTrackingRequest.java` (`@DecimalMin/@DecimalMax` cho lat ±90, lng ±180, `@PastOrPresent` timestamp, không nhận timestamp quá 5 phút trước), `simulator.js` (gửi header)
- Create: `src/main/java/evrent/security/DeviceTokenAuthFilter.java`
- Test: `src/test/java/evrent/tracking/DeviceAuthTest.java`

**Interfaces:**
- Produces: header `X-Device-Token`; DB chỉ lưu SHA-256 hex; endpoint xoay token trả token gốc **một lần** (`{ "deviceToken": "..." }`), chỉ owner của xe hoặc ADMIN.

- [ ] **Step 1: Test đỏ:** `locationWithoutDeviceTokenReturns401`; `deviceTokenOfOtherVehicleReturns403` (token xe A gửi `vehicleId` xe B); `validDeviceTokenAccepted`; `rotatingTokenInvalidatesOldOne`; `outOfRangeLatitudeReturns400`; `staleTimestampReturns400`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(tracking): authenticate GPS ingestion with per-vehicle device tokens [AUDIT-WS-03]`.

### Task 2.7: JWT — parse an toàn, TTL 24h, thu hồi được [AUTH-07, AUTH-14 phần 3, NEW-4]

**Files:**
- Create: `src/main/resources/db/migration/V5__profile_token_version.sql` (`ALTER TABLE profiles ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0`) + rollback
- Modify: `security/JwtService.java` (Jackson `ObjectMapper`, kiểm tra header `alg == "HS256"` và `typ == "JWT"`, thêm claim `ver`, `iss = "evrent"`), `security/JwtAuthenticationFilter.java` (so `ver` với `profile.tokenVersion`; viết JSON lỗi bằng `ObjectMapper`), `config/WebSocketAuthInterceptor.java` (cùng kiểm tra), `entity/Profile.java` (`tokenVersion`), `application.properties` (`app.jwt.expiration-hours=24`, bỏ `expiration-days`)
- Modify các nơi phải tăng `tokenVersion`: đổi mật khẩu, reset mật khẩu, admin ban, admin đổi role (`AuthServiceImpl`, `AdminServiceImpl`, `ProfileServiceImpl`)
- Test: `src/test/java/evrent/auth/JwtLifecycleTest.java`

**Interfaces:**
- Produces: `JwtService.generateToken(Profile): String`; `JwtService.parse(String token): Optional<JwtClaims>` với `record JwtClaims(UUID profileId, String role, int tokenVersion, long exp)`. Thay `isTokenValid` + `extractProfileId` bằng `parse` ở mọi chỗ gọi.

- [ ] **Step 1: Test đỏ:** `tokenWithAlgNoneRejected`; `tokenWithTamperedPayloadRejected`; `tokenExpiresAfter24Hours` (dùng `Clock` inject được); `tokenIssuedBeforePasswordChangeIsRejected`; `tokenOfBannedUserRejectedAfterBan`; `stompConnectWithRevokedTokenIsRejected`; `banReasonWithQuotesProducesValidJson` (`banReason = "a\"b"` → body parse được bằng `ObjectMapper`).
- [ ] **Step 2–4:** FAIL → cài đặt → PASS. Chạy lại toàn bộ test auth (`-Dtest='evrent.auth.*'`) → PASS.
- [ ] **Step 5:** Commit `fix(jwt): Jackson parsing, 24h TTL and token-version revocation [AUDIT-AUTH-07][AUDIT-NEW-4]`.

### Task 2.8: Rate limit [RL-01, RL-02, RL-03]

**Files:**
- Modify: `security/RateLimitAspect.java`, `annotation/RateLimit.java` (thêm `boolean failClosed() default false`), các controller liệt kê ở RL-02: `AuthController` (login, verify-email, reset-password, change-password), `OAuthController` (login, submit-email, confirm-link), `RentalController` (POST `/rentals`), `LocationTrackingController`, `TripChatController` (upload, messages), `PaymentController` (POST rental payment, webhook)
- Modify: `application.properties` (`app.ratelimit.trusted-proxies=${TRUSTED_PROXIES:}`)
- Test: `src/test/java/evrent/security/RateLimitTest.java`

Quy tắc:
- Chỉ đọc `X-Forwarded-For` khi `request.getRemoteAddr()` thuộc `trusted-proxies`; lấy IP **phải nhất** không thuộc trusted list.
- Lua: luôn đặt lại `EXPIRE` nếu `TTL == -1`.
- Email dùng làm key được `trim().toLowerCase(Locale.ROOT)`; mở rộng `extractEmailFromArgs` cho `LoginRequest`, `VerifyEmailRequest`, `ConfirmOAuthLinkRequest`.
- Redis lỗi: `failClosed=true` → 503; ngược lại cho qua + log ERROR (D4). Endpoint `/auth/**`, `/payments/**` đặt `failClosed = true`.

- [ ] **Step 1: Test đỏ:** `spoofedXForwardedForFromUntrustedClientIsIgnored`; `xForwardedForFromTrustedProxyIsUsed`; `emailCaseVariantsShareBucket`; `keyWithoutTtlGetsTtl`; `redisDownFailsClosedOnAuth` (dừng container Redis hoặc mock template ném `RedisConnectionFailureException` → 503); `redisDownFailsOpenOnVehicleList`; `loginIsRateLimited` (vượt limit → 429 có `Retry-After`).
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(ratelimit): trusted-proxy IP resolution, coverage and failure policy [AUDIT-RL-01][AUDIT-RL-02][AUDIT-RL-03]`.

### Task 2.9: OTP băm và chính sách mật khẩu [AUTH-14, AUTH-15]

**Files:**
- Modify: `dto/PendingRegistration.java:22`, `dto/PendingOAuthLink.java:22` (lưu `otpHash` thay `otp`), `service/impl/OtpServiceImpl.java`, `service/impl/PendingRegistrationServiceImpl.java`, `dto/RegisterWithPhoneRequest.java:21`, `dto/ResetPasswordRequest.java`, `dto/ChangePasswordRequest.java`, `controller/OAuthController.java:48-55` (`/auth/oauth/config` đọc từ cấu hình thật)
- Create: `src/main/java/evrent/validation/StrongPassword.java` (+ validator)
- Test: `src/test/java/evrent/auth/OtpStorageTest.java`, `src/test/java/evrent/auth/PasswordPolicyTest.java`

- [ ] **Step 1: Test đỏ:** `otpIsNotStoredInPlaintext` (đọc thẳng key Redis, không chứa chuỗi OTP); `hashedOtpStillVerifies`; password: `"12345678"` bị từ chối, `"abcdefgh"` bị từ chối, `"Abcd1234"` hợp lệ, chuỗi 73 byte bị từ chối (giới hạn BCrypt 72 byte); `oauthConfigReturnsConfiguredClientId`.
- [ ] **Step 2–4:** FAIL → cài đặt (HMAC-SHA256 với `app.otp.pepper`, thêm vào `StartupSecretsValidator`) → PASS.
- [ ] **Step 5:** Commit `fix(auth): hash OTPs at rest and enforce password policy [AUDIT-AUTH-14][AUDIT-AUTH-15]`.

---

## Giai đoạn 3 — Chống đặt trùng lịch và đồng thời

### Task 3.1: Ràng buộc EXCLUDE ở PostgreSQL [DBK-04]

**Files:**
- Create: `src/main/resources/db/migration/V6__rental_no_overlap.sql` + `db/rollback/R6__rental_no_overlap.sql`
- Modify: `entity/Rental.java` (thêm `bufferMinutes` Integer), `RentalServiceImpl.createRental` (gán `bufferMinutes` = 120 cho CAR, 30 cho loại khác), `exception/GlobalExceptionHandler.java` (map `DataIntegrityViolationException` có SQLState `23P01` → 409 "Khung giờ đã có người đặt.")
- Test: `src/test/java/evrent/rental/RentalOverlapConstraintTest.java`

Nội dung migration:

```sql
CREATE EXTENSION IF NOT EXISTS btree_gist;
UPDATE rentals SET status = 'PENDING_APPROVAL' WHERE status = 'PENDING';
ALTER TABLE rentals ADD COLUMN buffer_minutes INTEGER NOT NULL DEFAULT 30;
-- pre-check: dừng migration nếu dữ liệu cũ đã chồng lịch
DO $$ BEGIN
  IF EXISTS (
    SELECT 1 FROM rentals a JOIN rentals b
      ON a.vehicle_id = b.vehicle_id AND a.id < b.id
     AND a.status IN ('PENDING_APPROVAL','APPROVED','AWAITING_PAYMENT','ACTIVE')
     AND b.status IN ('PENDING_APPROVAL','APPROVED','AWAITING_PAYMENT','ACTIVE')
     AND tsrange(a.start_time - make_interval(mins => a.buffer_minutes), a.end_time + make_interval(mins => a.buffer_minutes))
      && tsrange(b.start_time - make_interval(mins => b.buffer_minutes), b.end_time + make_interval(mins => b.buffer_minutes))
  ) THEN RAISE EXCEPTION 'Overlapping active rentals exist; resolve before migrating'; END IF;
END $$;
ALTER TABLE rentals ADD CONSTRAINT rentals_no_overlap EXCLUDE USING gist (
  vehicle_id WITH =,
  tsrange(start_time - make_interval(mins => buffer_minutes), end_time + make_interval(mins => buffer_minutes)) WITH &&
) WHERE (status IN ('PENDING_APPROVAL','APPROVED','AWAITING_PAYMENT','ACTIVE'));
```

(Vì `make_interval` là IMMUTABLE nên dùng được trong biểu thức index. Nếu Postgres báo không IMMUTABLE, đổi thành `buffer_minutes * interval '1 minute'`.)

- [ ] **Step 1: Test đỏ:** `dbRejectsOverlappingActiveRentalsEvenIfRedisBypassed` (insert thẳng qua `rentalRepository.saveAndFlush` 2 đơn chồng nhau → lần 2 ném `DataIntegrityViolationException`); `cancelledRentalDoesNotBlock`; `bufferIsRespected` (CAR: đơn B bắt đầu 1 giờ sau khi A kết thúc → bị chặn; 4 giờ 1 phút sau → được); API trả 409 khi va chạm.
- [ ] **Step 2–4:** FAIL → migration + mapping → PASS; `FlywayAndSchemaValidationTest` PASS.
- [ ] **Step 5:** Commit `fix(db): add EXCLUDE constraint preventing overlapping rentals [AUDIT-DBK-04]`.

### Task 3.2: Sửa Lua giữ chỗ, xác nhận nguyên tử, múi giờ [DBK-01, DBK-05, DBK-07]

**Files:**
- Modify: `service/impl/VehicleSlotReservationServiceImpl.java`
- Create: `src/main/java/evrent/config/TimeConfig.java` — bean `Clock` (zone `Asia/Ho_Chi_Minh`) và hằng `AppTime.ZONE`
- Test: `src/test/java/evrent/rental/SlotReservationTest.java`

Thay đổi:
- Score của member = `end + gap` (thời điểm slot thật sự hết chặn). Dọn rác: `ZREMRANGEBYSCORE key -inf (now` — chỉ xoá slot đã kết thúc.
- Chỉ duyệt ứng viên có score `> reqStart - gap` bằng `ZRANGEBYSCORE key (reqStart-gap +inf`.
- `confirmSlot` thành một Lua script đổi tên member (`ZREM` cũ + `ZADD` mới) trong cùng một lệnh.
- Mọi phép đổi epoch dùng `atZone(AppTime.ZONE).toEpochSecond()`; `now` lấy từ `Clock`.
- Khi deploy: xoá các key `vehicle:slots:*` cũ (ghi vào runbook triển khai ở Task 5.5).

- [ ] **Step 1: Test đỏ:** `multiDayRentalStartedYesterdayStillBlocksOverlap` (đơn 3 ngày bắt đầu 30 giờ trước → đặt chồng bị từ chối); `finishedSlotsArePurged`; `confirmSlotIsAtomic` (sau confirm chỉ còn 1 member mang `rentalId` chính thức, không còn `reservationId`); `epochUsesVietnamZone` (`LocalDateTime 2026-01-01T07:00` → epoch `1767225600`).
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(booking): score slots by end time, atomic confirm, explicit zone [AUDIT-DBK-01][AUDIT-DBK-05][AUDIT-DBK-07]`.

### Task 3.3: Nạp slot từ DB không race giữa nhiều node [DBK-02]

**Files:**
- Modify: `service/impl/VehicleSlotReservationServiceImpl.java` (`ensureSlotsLoaded`, `loadSlotsFromDb`)
- Test: `SlotReservationTest`

Cách làm: bỏ `synchronized`. Dùng khoá `SET vehicle:slots:lock:{vehicleId} <uuid> NX PX 5000`; ai giữ khoá thì nạp DB và thêm member sentinel `__loaded__` (score `+inf`) để set rỗng vẫn được coi là đã nạp; người không giữ khoá chờ tối đa 2s (poll 50ms) tới khi thấy sentinel, quá hạn thì ném `ServiceUnavailableException` (503). Script giữ chỗ bỏ qua member `__loaded__`.

- [ ] **Step 1: Test đỏ:** `concurrentBookingAfterRedisFlushAllowsExactlyOne` (`FLUSHDB` rồi 20 luồng đặt cùng khung giờ qua API → đúng 1 HTTP 200/201, 19 HTTP 409); `emptyVehicleIsMarkedLoaded`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(booking): distributed warmup lock with loaded sentinel [AUDIT-DBK-02]`.

### Task 3.4: Trả slot ở mọi đường thoát, hạn duyệt/thanh toán đúng [DBK-03, NEW-3]

**Files:**
- Create: `src/main/java/evrent/domain/event/RentalStatusChangedEvent.java` (`record(UUID rentalId, UUID vehicleId, RentalStatus from, RentalStatus to)`), `src/main/java/evrent/service/RentalSlotReleaseListener.java`
- Create: `src/main/resources/db/migration/V7__rental_awaiting_payment_since.sql` (`ALTER TABLE rentals ADD COLUMN awaiting_payment_since TIMESTAMP(6)`) + rollback
- Modify: `domain/RentalStateMachine.java` hoặc service gọi nó — publish event mỗi lần đổi trạng thái; `service/RentalTimeoutService.java`; `RentalServiceImpl.createRental` (đưa `confirmSlot` vào `TransactionSynchronization.afterCommit`, rollback thì `releaseSlot`)
- Test: `src/test/java/evrent/rental/SlotLifecycleTest.java`

**Interfaces:**
- Consumes: `RentalStateMachine` (Task 1.3), `VehicleSlotReservationService.releaseSlot` (đã có).
- Produces: `@TransactionalEventListener(phase = AFTER_COMMIT)` gọi `releaseSlot` khi `to ∈ {REJECTED, CANCELLED, COMPLETED}`.

Hạn (D10): `PENDING_APPROVAL` huỷ khi `createdAt + 24h < now` **hoặc** `startTime <= now`; `AWAITING_PAYMENT` huỷ khi `awaitingPaymentSince + 15m < now`.

- [ ] **Step 1: Test đỏ:** `rejectReleasesSlot`; `cancelReleasesSlot`; `timeoutReleasesSlot`; `completedReleasesSlot`; `pendingApprovalSurvives15Minutes` (tạo lúc now-20m, startTime mai → vẫn `PENDING_APPROVAL`); `pendingApprovalExpiresAt24h`; `awaitingPaymentExpiresAfter15MinutesFromApprovalNotCreation`; `dbRollbackAfterReserveReleasesRedisSlot`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(booking): release slots on every terminal transition and fix expiry windows [AUDIT-DBK-03][AUDIT-NEW-3]`.

### Task 3.5: Optimistic locking và cập nhật nguyên tử ghế/coupon [DB-04]

**Files:**
- Create: `src/main/resources/db/migration/V8__optimistic_locking.sql` (`ADD COLUMN version BIGINT NOT NULL DEFAULT 0` cho `trip_posts`, `coupons`, `rentals`, `payments`, `commission_invoices`) + rollback
- Modify: các entity tương ứng (`@Version private Long version;`), `repository/CouponRepository.java` (`@Modifying @Query("UPDATE Coupon c SET c.usedCount = c.usedCount + 1 WHERE c.code = :code AND (c.maxUses IS NULL OR c.usedCount < c.maxUses)") int tryRedeem(String code)`), `repository/TripPostRepository.java` (`int tryReserveSeats(UUID postId, int seats)` cùng kiểu, set `FULL` khi về 0), `TripBookingServiceImpl.java:118-128,217`, `RentalServiceImpl` (redeem coupon khi đơn được tạo, hoàn lại khi đơn huỷ trước khi ACTIVE), `GlobalExceptionHandler` (`ObjectOptimisticLockingFailureException` → 409)
- Test: `src/test/java/evrent/concurrency/OptimisticLockingTest.java`

(Kiểm tra tên field `maxUses` thật trong `Coupon.java` trước khi viết query.)

- [ ] **Step 1: Test đỏ:** `couponCannotBeRedeemedBeyondLimit` (limit 5, 30 luồng → đúng 5 thành công); `seatsNeverGoNegative` (3 ghế, 10 luồng mỗi luồng 1 ghế → 3 `ACCEPTED`, `availableSeats == 0`, status `FULL`); `concurrentRentalUpdateYields409`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(concurrency): optimistic locking and atomic seat/coupon updates [AUDIT-DB-04]`.

---

## Giai đoạn 4 — Dữ liệu, hiệu năng, realtime

### Task 4.1: DTO thay entity trong response [DB-02]

**Files:**
- Create: `src/main/java/evrent/dto/response/` — `VehicleResponse`, `OwnerSummary(id, fullName, avatarUrl, isVerified)`, `RentalResponse`, `PaymentResponse`, `ProfileResponse` (đầy đủ, chỉ cho chính mình/ADMIN), `PublicProfileResponse`, `ReportResponse`, `CouponResponse`; `src/main/java/evrent/mapper/*Mapper.java` (viết tay, static method `toResponse`)
- Modify: tất cả controller đang trả `ApiResponse<Rental|Vehicle|Profile|Payment|Report|Coupon>` (37 chỗ; grep `ResponseEntity<ApiResponse<(List<)?(Rental|Vehicle|Profile|Payment|Report|Coupon)>`)
- Modify: entity — bỏ `@JsonIgnoreProperties`/quan hệ ngược không còn cần
- Test: `src/test/java/evrent/api/PiiExposureTest.java`

- [ ] **Step 1: Test đỏ:** `publicVehicleListDoesNotExposeOwnerPii` (JSON không chứa `bankAccountNumber`, `idCardNumber`, `phone`, `email`, `password`); `profileByIdForOtherUserIsPublicOnly`; `paymentResponseOmitsQrForNonParticipants` (đã 403, xác nhận lại); `noEndpointReturnsPasswordHash` (gọi một loạt GET chính, assert không có field `password`).
- [ ] **Step 2–4:** FAIL → cài đặt theo từng controller (mỗi controller một commit nhỏ nếu muốn) → PASS. Chạy `npm run build` frontend sau khi đối chiếu tên field.
- [ ] **Step 5:** Commit `fix(api): return DTOs instead of entities to stop PII leakage [AUDIT-DB-02]`.

### Task 4.2: Index, truy vấn không gian, thống nhất key GEO [DB-03]

**Files:**
- Create: `src/main/resources/db/migration/V9__indexes.sql` + rollback: index cho mọi cột FK (`rentals.vehicle_id`, `rentals.user_id`, `rentals.owner_id`, `payments.rental_id`, `payments.user_id`, `trip_messages.conversation_id, sent_at`, `trip_bookings.post_id`, `trip_bookings.passenger_id`, `notifications.user_id, created_at`, `reviews.vehicle_id`, `rental_tracking.rental_id, recorded_at`), `rentals(status, created_at)`, `CREATE INDEX vehicles_location_gist ON vehicles USING gist(location)`
- Modify: `service/RedisGeoService.java:20` và `service/LocationTrackingService.java:29` dùng chung hằng `GeoKeys.CURRENT = "vehicle:geo:current"`; `repository/VehicleRepository.java` thêm native query `findWithinMeters(double lat, double lng, double meters)` dùng `ST_DWithin(location::geography, ST_SetSRID(ST_MakePoint(:lng,:lat),4326)::geography, :meters)`; `VehicleServiceImpl.java:261-308` fallback sang DB khi Redis trả rỗng
- Test: `src/test/java/evrent/vehicle/NearbyVehiclesTest.java`

- [ ] **Step 1: Test đỏ:** `nearbyUsesRealtimeLocation` (gửi GPS mới cho xe → `/vehicles/nearby` trả xe theo vị trí mới); `nearbyFallsBackToPostgisWhenRedisEmpty`; `gistIndexExists` (query `pg_indexes`).
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(db): add FK/GIST indexes and unify realtime geo key [AUDIT-DB-03]`.

### Task 4.3: LAZY fetch, N+1, phân trang [OPS-07 phần hiệu năng]

**Files:**
- Modify: 21 chỗ `FetchType.EAGER` trong `entity/` → `LAZY`; thêm `@EntityGraph` ở repository cho các truy vấn cần quan hệ; `VehicleServiceImpl.java:82,190` (`getAvailableVehicles` – thay vòng `findByVehicleId` bằng 1 truy vấn `NOT EXISTS`), `AdminServiceImpl` (`getLowRatedOwners` gộp query), `TripConversationServiceImpl.mapToDTO` (lấy tin cuối bằng query `findTopByConversationIdOrderBySentAtDesc`)
- Modify: các endpoint danh sách nhận `Pageable` (`@PageableDefault(size = 20)`, giới hạn `spring.data.web.pageable.max-page-size=100`), trả `PageResponse<T>(content, page, size, totalElements)`
- Test: `src/test/java/evrent/perf/QueryCountTest.java` (bật `hibernate.generate_statistics` trong test, đếm `prepareStatementCount`)

- [ ] **Step 1: Test đỏ:** `listVehiclesUsesBoundedQueries` (50 xe → ≤ 3 câu SQL); `myConversationsUsesBoundedQueries` (20 hội thoại → ≤ 4 câu); `pageSizeIsCappedAt100`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS; chạy toàn bộ test để bắt `LazyInitializationException` (đặt `spring.jpa.open-in-view=false` để lộ lỗi sớm).
- [ ] **Step 5:** Commit `perf(jpa): lazy associations, remove N+1, paginate list endpoints [AUDIT-OPS-07]`.

### Task 4.4: Batch lưu hành trình ghi đúng rental [DB-05]

**Files:**
- Modify: `util/LocationBatchSyncTask.java:70-78` (tra rental `ACTIVE` của xe; không có thì bỏ qua), `repository/RentalRepository.java` (`Optional<Rental> findFirstByVehicleIdAndStatus(UUID, RentalStatus)` hoặc lấy theo lô `findByVehicleIdInAndStatus`)
- Create: `src/main/resources/db/migration/V10__rental_tracking_fk.sql`: xoá dòng `rental_tracking` mà `rental_id` không tồn tại trong `rentals` (ghi số dòng ra `RAISE NOTICE`), rồi thêm FK `rental_id → rentals(id)` + rollback
- Test: `src/test/java/evrent/tracking/LocationBatchSyncTest.java`

- [ ] **Step 1: Test đỏ:** `batchStoresActiveRentalId`; `vehicleWithoutActiveRentalIsSkipped`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(tracking): persist real rentalId in batch sync and add FK [AUDIT-DB-05]`.

### Task 4.5: Chat chạy được nhiều node [WS-04]

**Files:**
- Modify: `service/impl/TripMessageServiceImpl.java:80-90` (publish `TripMessageDTO` lên Redis channel `chat_messages` **sau commit**), `service/ChatRedisSubscriber.java` (nhận và `convertAndSend` cục bộ), `config/RedisConfig.java` (đăng ký listener nếu chưa)
- Test: `src/test/java/evrent/chat/ChatFanoutTest.java`

- [ ] **Step 1: Test đỏ:** `messageIsPublishedToRedisAfterCommit` (subscribe channel bằng `RedisMessageListenerContainer` riêng trong test, nhận đúng 1 bản tin); `rolledBackMessageIsNotPublished`; `subscriberForwardsToStompTopic` (mock `SimpMessagingTemplate`).
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(chat): fan out chat messages through Redis for multi-node [AUDIT-WS-04]`.

### Task 4.6: Cảnh báo trộm tin cậy [THFT-01, THFT-02, THFT-03]

**Files:**
- Modify: `service/TheftAlertSubscriber.java`, `service/VehicleServiceImpl.java:206-218` (đổi vị trí gốc → xoá `alert:state:{vehicleId}`)
- Create: `src/main/java/evrent/service/TheftSignalWatchdog.java` (job mỗi 5 phút, bọc `RedisJobLock` từ Task 5.1)
- Test: `src/test/java/evrent/theft/TheftAlertTest.java`

Quy tắc (D5):
- Xử lý mỗi bản tin trong khoá `SET alert:lock:{vehicleId} NX PX 3000`; không lấy được khoá thì bỏ qua.
- Lọc nhiễu: bỏ điểm GPS cho vận tốc suy ra > 200 km/h so với điểm trước.
- Đứng yên > 10h chỉ cảnh báo khi xe **đang có đơn `ACTIVE`** và vị trí cách điểm trả xe > 1 km.
- Watchdog: xe có đơn `ACTIVE` mà không có GPS > 30 phút → cảnh báo "mất tín hiệu".
- Chống trùng: cùng loại cảnh báo cho cùng xe tối đa 1 lần / 60 phút (`SET alert:cooldown:{vehicleId}:{type} NX EX 3600`).
- Lưu `Notification` vào DB trước, sau đó mới `convertAndSend`.

- [ ] **Step 1: Test đỏ:** `singleGpsJumpDoesNotAlert`; `parkedVehicleWithoutRentalDoesNotAlertAfter10h`; `activeRentalStillFor10hAlertsOnce` (gửi 5 bản tin → 1 notification); `signalLossDuringActiveRentalAlerts`; `homeChangeResetsState`; `alertPersistedEvenIfOwnerOffline`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(theft): dedupe, noise filter, signal-loss watchdog, persisted alerts [AUDIT-THFT-01][AUDIT-THFT-02][AUDIT-THFT-03]`.

### Task 4.7: Lịch sử chat phân trang và kiểm tra dữ liệu [WS-06]

**Files:**
- Modify: `controller/TripChatController.java` (`GET …/messages?before=<ISO>&limit=50`, tối đa 100), `dto/TripMessageDTO.java` (`@Size(max = 2000)` cho `content`; `mediaUrl` phải khớp `^/trip-posts/chat/media/{conversationId}/`), `TripMessageRepository` (query keyset theo `sentAt`)
- Test: `src/test/java/evrent/chat/ChatHistoryTest.java`

- [ ] **Step 1: Test đỏ:** `historyIsPagedWithCursor` (120 tin → trang đầu 50 tin mới nhất, `before` trả 50 tin tiếp theo); `contentOver2000CharsRejected`; `foreignMediaUrlRejected`.
- [ ] **Step 2–4:** FAIL → cài đặt (thêm `@Valid` ở `sendMessage`) → PASS.
- [ ] **Step 5:** Commit `fix(chat): cursor pagination and message validation [AUDIT-WS-06]`.

### Task 4.8: Hoàn tất chuyến đi chung để có thể đánh giá [OPS-06 phần 4]

**Files:**
- Modify: `controller/TripBookingController.java` (`POST /trip-bookings/{id}/complete`), `service/impl/TripBookingServiceImpl.java`
- Test: `src/test/java/evrent/trip/TripCompletionTest.java`

- [ ] **Step 1: Test đỏ:** `driverCanCompleteAcceptedBookingAfterDeparture`; `passengerCannotComplete` → 403; `cannotCompleteBeforeDeparture` → 409; `reviewAllowedAfterCompletion`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `feat(trip): allow driver to complete bookings so reviews work [AUDIT-OPS-06]`.

---

## Giai đoạn 5 — Vận hành và chất lượng code

### Task 5.1: Khoá phân tán cho scheduler, thread pool, mock telemetry [OPS-03, OPS-04, NEW-2]

**Files:**
- Create: `src/main/java/evrent/scheduling/RedisJobLock.java`, `src/main/java/evrent/config/SchedulingConfig.java` (`ThreadPoolTaskScheduler` pool size 4, xoá `@EnableScheduling` thừa ở `LocationBatchSyncTask`)
- Modify: `service/RentalTimeoutService.java`, `util/LocationBatchSyncTask.java`, `util/CommissionScheduler.java`, `service/TheftSignalWatchdog.java` (bọc `RedisJobLock`); `service/MockTelemetryService.java` (`matchIfMissing = false`, thêm `@Profile("dev")`, **không** set `SecurityContext` — gọi thẳng repository/service nội bộ không cần quyền, hoặc set và xoá trong `finally`)
- Test: `src/test/java/evrent/scheduling/SchedulingSafetyTest.java`

**Interfaces:**
- Produces: `RedisJobLock.runExclusively(String jobName, Duration ttl, Runnable job): boolean` — `SET job:lock:{jobName} <instanceId> NX PX ttl`, giải phóng bằng Lua so sánh `instanceId`.

- [ ] **Step 1: Test đỏ:** `jobRunsOnceAcrossTwoCallers` (2 luồng gọi đồng thời → job chạy 1 lần); `lockReleasedOnlyByOwner`; `mockTelemetryDisabledByDefault` (context không có bean khi không set property); `schedulerThreadHasNoLeftoverAuthentication` (sau khi chạy `MockTelemetryService.simulateTelemetry()` trong profile dev, `SecurityContextHolder.getContext().getAuthentication()` là `null`); `commissionSchedulerCreatesOneInvoicePerOwnerPerMonth` khi gọi 2 lần.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(ops): distributed scheduler locks and safe mock telemetry [AUDIT-OPS-03][AUDIT-OPS-04][AUDIT-NEW-2]`.

### Task 5.2: Xử lý lỗi và log [OPS-05]

**Files:**
- Modify: `exception/GlobalExceptionHandler.java` (bỏ `printStackTrace`; 500 trả `"Đã có lỗi xảy ra. Mã lỗi: {traceId}"`, log ERROR kèm `traceId`; thêm handler: `IllegalArgumentException` → 400, `MethodArgumentTypeMismatchException` → 400, `HttpMessageNotReadableException` → 400, `MaxUploadSizeExceededException` → 413, `ServiceUnavailableException` → 503), `application.properties` (`spring.jpa.show-sql=false`, `server.error.include-message=never`, `server.error.include-stacktrace=never`)
- Create: `src/main/java/evrent/config/TraceIdFilter.java` (đặt `traceId` vào MDC và header `X-Trace-Id`)
- Modify: thay 28 chỗ `new RuntimeException/IllegalArgumentException/IllegalStateException` trong service bằng `BadRequestException` / `ResourceNotFoundException` / `ConflictException` / `ServiceUnavailableException` phù hợp (grep để duyệt từng chỗ)
- Test: `src/test/java/evrent/api/ErrorHandlingTest.java`

- [ ] **Step 1: Test đỏ:** `unexpectedErrorHidesInternalMessage` (endpoint test ném `RuntimeException("SQL secret")` → body không chứa `"SQL secret"`, có `X-Trace-Id`); `badUuidPathReturns400`; `malformedJsonReturns400`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(api): hide internal errors, add trace ids, typed exceptions [AUDIT-OPS-05]`.

### Task 5.3: `@Valid` cho mọi request body [OPS-07 phần validation]

**Files:**
- Modify: `AdminController`, `RentalController` (4 chỗ thiếu), `ReportController`, `TripBookingController`, `TripChatController`, `TripInteractionController`, `TripPostController` — thêm `@Valid`; bổ sung ràng buộc trong DTO tương ứng (`@NotNull`, `@Size`, `@Positive`, `@Future` cho thời gian khởi hành, `@Min(1) @Max(8)` cho số ghế)
- Test: `src/test/java/evrent/api/RequestValidationTest.java`

- [ ] **Step 1: Test đỏ** (mỗi controller 1 case body không hợp lệ → 400 với map lỗi theo field): ví dụ `tripPostWithZeroSeatsRejected`, `tripBookingWithNegativeSeatsRejected`, `reportWithoutReasonRejected`, `banUserWithoutReasonRejected`, `tripCommentOver1000CharsRejected`.
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `fix(api): validate all request bodies [AUDIT-OPS-07]`.

### Task 5.4: Healthcheck và cấu hình production [D11]

**Files:**
- Modify: `pom.xml` (thêm `spring-boot-starter-actuator`), `application.properties` (`management.endpoints.web.exposure.include=health,info`, `management.endpoint.health.probes.enabled=true`), `application-prod.properties` (`logging.level.root=INFO`, `spring.jpa.open-in-view=false`), `config/SecurityConfig.java` (`/actuator/health/**` permitAll, còn lại của actuator bị chặn)
- Test: `src/test/java/evrent/ops/ActuatorTest.java`

- [ ] **Step 1: Test đỏ:** `healthIsPublicAndUp`; `envEndpointIsNotExposed` (`/actuator/env` → 404/401).
- [ ] **Step 2–4:** FAIL → cài đặt → PASS.
- [ ] **Step 5:** Commit `feat(ops): expose health probes only [AUDIT-OPS-08]`.

### Task 5.5: Đồng bộ frontend, simulator và runbook triển khai

**Files:**
- Modify: `frontend/src/services/stompService.js` (gửi `Authorization` khi CONNECT, topic theo xe), `frontend/src/services/api.js` (xử lý 401 → đăng xuất; đọc DTO mới; hiển thị trạng thái `APPROVED` / chờ xác nhận tiền mặt; URL media chat mới kèm token qua `fetch` → `blob:`), `simulator.js` (header `X-Device-Token`)
- Create: `docs/audit/DEPLOY_RUNBOOK.md`: thứ tự deploy (backup `pg_dump` → chạy migration V2–V10 theo đúng thứ tự số → xoá `vehicle:slots:*` và `alert:state:*` trên Redis → deploy backend → deploy frontend), cách rollback từng migration bằng `db/rollback/R*.sql`, biến môi trường mới (`TRUSTED_PROXIES`, `APP_OTP_PEPPER`, `APP_FRONTEND_BASE_URL`, `UPLOAD_DIR`)

- [ ] **Step 1:** Cập nhật frontend; `cd frontend && npm run build && npm run lint` → không lỗi.
- [ ] **Step 2:** Chạy app + frontend local, kiểm tra tay các luồng: đăng nhập, đặt xe → owner duyệt → thanh toán QR (gọi webhook giả có secret) → `ACTIVE` → trả xe; chat 2 tài khoản; theo dõi vị trí xe đang thuê.
- [ ] **Step 3:** Commit `chore(frontend): align client with hardened API and WebSocket contract`.
- [ ] **Step 4:** `./mvnw -B verify` → BUILD SUCCESS, CI xanh. Cập nhật `docs/audit/AUDIT_REPORT.md` đánh dấu `FIXED (<sha>)` cho từng ID.

---

## Bảng đối chiếu finding → task

| Finding | Task | Finding | Task |
|---|---|---|---|
| AUTH-06 | 2.1 | DBK-01, 05, 07 | 3.2 |
| AUTH-07 | 0.2, 2.7 | DBK-02 | 3.3 |
| AUTH-10 | 2.2 | DBK-03 | 3.4 |
| AUTH-13 | 2.3 | DBK-04 | 3.1 |
| AUTH-14 | 2.7, 2.9 | DBK-06 | 1.4 |
| AUTH-15 | 2.9 | DB-02 | 4.1 |
| RL-01, 02, 03 | 2.8 | DB-03 | 4.2 |
| PAY-01 | 1.1 | DB-04 | 3.5 |
| PAY-02, 04 | 0.2, 1.2 | DB-05 | 4.4 |
| PAY-03 | 1.3 | WS-01, 05 | 2.4 |
| PAY-05 | 1.5 | WS-02 | 2.5 |
| PAY-06 | 1.6 | WS-03 | 2.6 |
| PAY-07 | 1.4 | WS-04 | 4.5 |
| THFT-01, 02, 03 | 4.6 | WS-06 | 4.7 |
| OPS-03, 04 | 5.1 | OPS-05 | 5.2 |
| OPS-06 | 1.3, 4.8 | OPS-07 | 1.6, 4.3, 5.3 |
| NEW-1 | 0.1 | NEW-2 | 5.1 |
| NEW-3 | 3.4 | NEW-4 | 2.7 |
| NEW-5 | 0.2, 0.3, 0.4 | Healthcheck | 5.4 |

## Thứ tự phụ thuộc

- 0.1 → mọi task (test phải compile). 0.2 trước 1.2 và 2.9.
- 1.3 trước 1.2, 3.4. 2.1 trước 2.3, 2.5. 2.7 trước 2.4 (test revoked token).
- 3.1 trước 3.2 → 3.3 → 3.4. 5.1 trước 4.6 (watchdog dùng `RedisJobLock`) — có thể làm 5.1 sớm ngay sau Giai đoạn 0.
- 4.1 và 5.5 làm sau cùng vì phá vỡ hợp đồng API với frontend nhiều nhất.

## Ước lượng

| Giai đoạn | Số task | Công (người-ngày) |
|---|---:|---:|
| 0 Nền móng | 5 | 1.5 |
| 1 Thanh toán | 6 | 5 |
| 2 Quyền truy cập | 9 | 7 |
| 3 Đặt trùng / đồng thời | 5 | 5 |
| 4 Dữ liệu / realtime | 8 | 8 |
| 5 Vận hành | 5 | 4 |
| **Tổng** | **38** | **~30.5** |
