# Kế hoạch khắc phục các rủi ro còn lại — EV Rent Backend

Ngày: 2026-12-15 · Branch: `audit-fixes` · Nguồn: kết quả rà soát toàn dự án sau đợt sửa AUTH/PAY/OPS.

## 0. Nguyên tắc thực thi

- Mỗi task = 1 commit nhỏ, theo TDD: viết test đỏ → sửa → xanh → commit (`fix(scope): … [ID]`).
- Không gộp thay đổi hành vi với refactor trong cùng commit.
- Migration chỉ thêm (V3, V4…), kèm `R3__…sql` rollback như V1/V2. Không sửa V1/V2.
- Mọi thay đổi phá vỡ client (đổi response, đổi endpoint) ghi vào mục "Breaking changes" cuối file.
- Cổng chất lượng mỗi phase: `./mvnw -B verify` xanh **trên máy/CI có Docker** (máy hiện tại không có Docker nên test Testcontainers chưa chạy được → xem P0-1).

> **Trạng thái (2026-12-15):** P0–P7 đã xong. P4 áp dụng phương án khuyến nghị của D4, D5, D7. Migration đã dùng: V3 (device key), V4 (EXCLUDE chống đặt trùng), V5 (coupon_counted, trip_posts.version), V6 (token_version, refresh_tokens), V7 (owner_applications, audit_logs), V8 (index), V9 (shedlock), V10 (sequence orderCode). D1 = DB, D2 = theo `RentalPricing`, D3 = admin duyệt OWNER đã chốt. Test tích hợp chạy không cần Docker: `tools/it-local.sh` (244 test, `./mvnw verify` có cổng JaCoCo).

## 1. Quyết định cần bạn chốt trước khi làm (chặn phase tương ứng)

| # | Quyết định | Khuyến nghị | Chặn |
|---|---|---|---|
| D1 | Nguồn sự thật chống đặt trùng: DB hay Redis | **DB** (EXCLUDE constraint) là nguồn sự thật; Redis chỉ là lớp chặn nhanh, lỗi Redis không được làm hỏng đặt xe | P2 |
| D2 | Thuê tối thiểu 60 phút, thuê lẻ làm tròn lên giờ, trần = giá ngày | Theo `RentalPricing` đã viết | P2-3 |
| D3 | Đăng ký OWNER: tự do hay phải admin duyệt | Đăng ký là USER; nâng OWNER qua duyệt admin (`isVerified`) | P5 |
| D4 | Rate limit khi Redis lỗi: fail-open hay fail-closed | Fail-closed cho `/auth/*`, fail-open cho phần còn lại | P4 |
| D5 | JWT: giữ tự viết hay chuyển sang thư viện (jjwt/nimbus), thêm refresh token | Chuyển sang thư viện, access 30 phút + refresh 7 ngày + `tokenVersion` | P4 |
| D6 | Nơi lưu upload: đĩa local hay S3/MinIO | Object storage; tạm thời đường dẫn tuyệt đối cấu hình được | P3 |
| D7 | Thêm dependency mới (ShedLock, thư viện JWT) | Đồng ý | P4, P6 |

## 2. Các phase

Thứ tự: P0 → P1 → P2 → P3 → P4 → P5 → P6 → P7. P1 và P2 có thể làm song song (khác file) nếu có 2 người.

---

### P0 — Nền tảng kiểm chứng (0.5 ngày)

**P0-1. Chạy được test tích hợp.** Cài Docker/Colima trên máy dev hoặc chỉ dựa CI. Xác nhận CI `ci.yml` xanh ở `audit-fixes` và ghi kết quả vào PR.
**P0-2. Gom việc dang dở.** Commit `RentalPricing.java` + `RentalPricingTest` + `AuthorizationIdorTest` (hiện untracked), quyết định commit hay bỏ `docs/`.
**P0-3. Dọn repo.** Xóa `simulator.js`, `user_route.geojson`, thư mục `EVRENT/` rỗng khỏi git/đĩa (hoặc chuyển vào `tools/`); thêm `docs/video/`, `.superpowers/` vào `.gitignore`; kiểm tra `RepositoryHygieneTest` vẫn xanh.
**Xong khi:** CI xanh, `git status` sạch.

---

### P1 — Khóa kênh real-time và tracking (CRITICAL: WS-01/02/03, AUTH-06, AUTH-10) (2 ngày)

**P1-1. STOMP bắt buộc xác thực.**
- File: `config/WebSocketAuthInterceptor.java`.
- `CONNECT` không có token hợp lệ → ném `MessageDeliveryException` (từ chối kết nối). Bổ sung kiểm tra `emailVerified` như HTTP filter.
- Với `SUBSCRIBE`/`SEND`: không có `accessor.getUser()` → từ chối.
- Test: `WebSocketSecurityTest` (CONNECT không token bị từ chối; token bị ban bị từ chối).

**P1-2. Phân quyền theo destination.**
- `SUBSCRIBE /topic/chat/{conversationId}`: chỉ participant của conversation.
- `SUBSCRIBE /topic/user/{id}/chat`: `id` phải bằng user hiện tại.
- `SUBSCRIBE /topic/vehicles`: tách thành `/topic/vehicle/{vehicleId}` — chỉ chủ xe, admin, hoặc người đang có rental ACTIVE của xe đó. Bỏ broadcast toàn bộ (`RedisMessageSubscriber`, `TheftAlertSubscriber`, đồng thời cập nhật frontend).
- Test: user A không subscribe được topic của hội thoại giữa B và C.

**P1-3. Origin WebSocket.** `WebSocketConfig`: thay `"*"` bằng danh sách `app.cors.allowed-origins`.

**P1-4. `POST /tracking/location`.**
- Bỏ `permitAll`. Thiết bị/simulator dùng API key theo xe (`vehicles.device_key_hash`, header `X-Device-Key`) hoặc JWT của chủ xe/admin.
- Kiểm tra `vehicleId` tồn tại và thuộc người gửi; validate biên lat/lng, speed ≥ 0, battery 0–100; rate limit theo vehicle.
- Cập nhật `simulator.js` (nếu giữ) gửi header mới.
- Test: không auth → 401; xe không thuộc mình → 403; tọa độ ngoài biên → 400.

**P1-5. Chat IDOR.**
- `TripConversationServiceImpl`: thêm `requireParticipant(conversationId)` dùng cho `getMessages`, `sendMessage`, `markAsRead`, `uploadMedia`.
- `getOrCreateConversation`: bỏ tham số `myUserId` khỏi controller (lấy từ `SecurityContext`); kiểm tra `otherUserId` tồn tại và khác mình; kiểm tra post tồn tại; `findExisting` đối xứng 2 chiều + unique index đã có.
- Test: user ngoài hội thoại đọc/gửi/đánh dấu đã đọc → 403.

**P1-6. IDOR chuyến đi.**
- `getPostBookings`: chỉ chủ bài (hoặc admin).
- `logLocation`: người gọi phải là hành khách (hoặc tài xế) của booking, booking ở trạng thái ACCEPTED, và validate lat/lng.
- `getShareInfo`/`getSharedLocations`: kiểm tra `isActive`; token ≥ 32 ký tự ngẫu nhiên (SecureRandom); chỉ trả tên tài xế/biển số (không lộ SĐT nếu không cần).
- Test bổ sung vào `AuthorizationIdorTest`.

**Xong khi:** test mới xanh; quét thủ công bằng 2 tài khoản không đọc/ghi chéo được.

---

### P2 — Đặt xe, tiền, coupon (CRITICAL/HIGH: DBK-01..07, PAY-07, DB-04) (3–4 ngày)

**P2-1. Migration V4 — ràng buộc chống đặt trùng.** (V3 đã dùng cho `vehicles.device_key_hash` ở P1-4.)
- `CREATE EXTENSION btree_gist;`
- `ALTER TABLE rentals ADD COLUMN blocked_range tstzrange GENERATED …` hoặc cột `block_start/block_end` (đã cộng gap theo loại xe) + `EXCLUDE USING gist (vehicle_id WITH =, tstzrange(block_start, block_end) WITH &&) WHERE (status IN ('AWAITING_PAYMENT','PENDING_APPROVAL','APPROVED','ACTIVE'))`.
- Script tiền kiểm: liệt kê các cặp rental đang chồng lấn trong dữ liệu hiện có, dừng migration nếu có (giống V2).
- `createRental` bắt `DataIntegrityViolationException` → 409 "khung giờ đã bị đặt".
- Test: 2 transaction đồng thời cùng xe cùng giờ → đúng 1 thành công (dùng `ConcurrentTestRunner`).

**P2-2. Sửa lớp Redis (chỉ còn là tối ưu).**
- `VehicleSlotReservationServiceImpl`: Lua lưu member theo rentalId, xóa slot hết hạn theo **end time** (không phải start); không cộng gap hai lần; dùng epoch UTC nhất quán (đổi `LocalDateTime` → `Instant` với `ZoneId` Asia/Ho_Chi_Minh ở một chỗ).
- Warm-up dùng `SET NX`/Lua thay `synchronized`; nếu Redis lỗi → bỏ qua, dựa vào DB.
- Mọi đường kết thúc đơn (`RentalTimeoutService`, reject, cancel, expire) gọi `releaseSlot`. Thêm job đối soát Redis ↔ DB mỗi giờ.
- Test: đơn thuê 3 ngày không bị xóa nhầm; timeout đơn giải phóng slot.

**P2-3. Pricing một nguồn.**
- `createRental` và `updateRental` đều gọi `RentalPricing.baseAmount/deposit`; xóa `calculateRentalAmount` và đoạn tính `toHours()` trong `updateRental`.
- Thuê < 60 phút → 400 (DBK-06). Dùng `BigDecimal` cho giảm giá phần trăm, đặt cọc, phí trễ, hoa hồng (PAY-07).
- Test mở rộng `RentalPricingTest`: 59 phút, 61 phút, 24h, 25h, trần giá ngày, làm tròn.

**P2-4. Coupon.**
- `usedCount` tăng nguyên tử khi tạo rental: `UPDATE coupons SET used_count = used_count + 1 WHERE id=? AND (max_uses IS NULL OR max_uses=0 OR used_count < max_uses)`; 0 dòng cập nhật → 400 hết lượt.
- Hoàn lượt khi đơn REJECTED/CANCELLED/expired; thêm `@Version`.
- Mỗi user dùng một mã tối đa N lần (cột `per_user_limit`, tùy chọn).
- Test: 20 request đồng thời với `maxUses=5` → đúng 5 thành công.

**P2-5. Ghế chuyến đi.**
- `TripPost` thêm `@Version` (hoặc `findByIdForUpdate`); `acceptBooking`/`cancelBooking` bắt `OptimisticLockingFailureException` → 409. Thêm CHECK `available_seats >= 0`.
- Test: 2 `acceptBooking` đồng thời với 1 ghế → 1 thành công.

**P2-6. Timeout & trạng thái xe.**
- `RentalTimeoutService`: hủy xong gọi `releaseSlot`; nếu cần đặt lại `Vehicle.status`; dùng cột `awaiting_payment_since` thay `updatedAt` (bỏ ghi chú "Task 3.4").
- `Vehicle.status` chỉ RENTED khi có rental ACTIVE chồng thời điểm hiện tại (tránh "một xe nhiều rental").

**Xong khi:** test đồng thời xanh; không còn ghi chú placeholder trong luồng rental.

---

### P3 — Lộ dữ liệu, upload, lỗi (HIGH: DB-02, OPS-05, AUTH-13) (2–3 ngày)

**P3-1. DTO thay entity.** Tạo `RentalResponse`, `VehicleResponse`, `PaymentResponse`, `ProfileResponse` (ẩn CCCD, GPLX, bank account với người không phải chủ/admin). Controller: `RentalController`, `VehicleController`, `PaymentController`, `ProfileController`, `ReportController`. Đổi `FetchType.EAGER` (21 chỗ) → `LAZY` + `@EntityGraph` ở truy vấn cần. Dùng MapStruct hoặc mapper tay.
**P3-2. Xử lý lỗi.** `GlobalExceptionHandler`: 500 chỉ trả thông điệp chung + `errorId`, log đầy đủ server-side; bỏ `printStackTrace`; thêm handler `HttpMessageNotReadableException`, `DataIntegrityViolationException` (409), `OptimisticLockingFailureException` (409), `AuthenticationException` (401).
**P3-3. Upload an toàn.** `FileUploadServiceImpl`: whitelist MIME + magic bytes (jpg/png/webp/mp4), giới hạn kích thước (`spring.servlet.multipart.max-file-size`), bỏ đuôi từ client (suy ra từ MIME), thư mục cấu hình `app.upload.dir` tuyệt đối; kiểm tra `conversationId` thuộc user; phục vụ `/uploads/chat/**` qua endpoint có kiểm quyền hoặc header `Content-Disposition: attachment` + `X-Content-Type-Options: nosniff`.
**P3-4. `@Valid` toàn bộ.** Thêm `@Valid` + constraint (`@NotNull`, `@Positive`, `@Size`, `@DecimalMin/Max`) cho 14 `@RequestBody` còn thiếu; thay `@RequestBody String content` và `Map<String,String>` bằng DTO.
**P3-5. Log.** `spring.jpa.show-sql=false` ở mặc định; chỉ bật ở profile `dev`.
**Xong khi:** test hợp đồng JSON không chứa `cccdNumber`, `passwordHash`, bank info với user thường.

---

### P4 — Xác thực và chống lạm dụng (HIGH: AUTH-07/14/15, RL-01..03) (2–3 ngày)

**P4-1. Rate limit.**
- Lấy IP từ `request.getRemoteAddr()`; chỉ tin `X-Forwarded-For` khi bật `server.forward-headers-strategy=native` sau proxy tin cậy.
- Thêm `@RateLimit` cho `login` (theo IP + username), `verify-email`, `resend-otp`, OAuth, tạo rental, upload, gửi tin nhắn, tracking.
- Sliding window (ZSET hoặc token bucket Lua) thay fixed window; áp D4.
- Test: 6 lần login sai liên tiếp → 429; giả `X-Forwarded-For` không lách được.

**P4-2. Khóa tài khoản mềm.** Đếm đăng nhập sai theo tài khoản (Redis, 5 lần/15 phút → khóa tạm).

**P4-3. JWT (theo D5).** Dùng thư viện đã kiểm chứng; kiểm tra `alg`, `iss`, `aud`; access ngắn + refresh token xoay vòng lưu hash trong DB; `tokenVersion` trên `profiles` để thu hồi khi đổi mật khẩu/ban/đổi quyền. Giữ tương thích token cũ trong 1 chu kỳ hết hạn (nếu cần).

**P4-4. OTP & mật khẩu.** Băm OTP (HMAC) trong Redis (AUTH-14); chính sách mật khẩu (độ dài ≥ 8 + chặn mật khẩu phổ biến, không bắt buộc ký tự đặc biệt) (AUTH-15).
**P4-5. Đổi email/SĐT.** `PUT /profiles/me`: đổi email/SĐT phải qua luồng OTP xác nhận email mới trước khi áp dụng.
**P4-6. Header bảo mật.** Bật HSTS, `X-Content-Type-Options`, `frame-options`; siết `setExposedHeaders`.

---

### P5 — Vai trò và quy trình nghiệp vụ (D3) (1–2 ngày)

- `registerWithPhone`/OAuth: mặc định USER; bỏ trường `role=OWNER` từ client. Thêm `POST /owner-applications` + admin duyệt (`isVerified=true`, role=OWNER).
- `markAsPaid` (commission): chỉ ADMIN hoặc qua webhook; kiểm tra trạng thái hiện tại; ghi audit.
- Nhật ký audit cho hành động admin (ban, đổi role, duyệt owner, hoàn tiền): bảng `audit_logs`.
- Test: USER gọi API đăng ký với `role=OWNER` vẫn thành USER.

---

### P6 — Vận hành, tác vụ nền, cảnh báo (HIGH: OPS-03/04, THFT-01..03, DB-03/05, DBK-08) (3 ngày)

**P6-1. Index (V8).** Thêm index cho FK/cột lọc: `rentals(vehicle_id,status)`, `rentals(user_id)`, `rentals(owner_id,status)`, `payments(rental_id)`, `payments(reference_code)`, `notifications(user_id,is_read)`, `trip_messages(conversation_id,sent_at)`, `trip_bookings(post_id)`, `trip_bookings(passenger_id)`, `vehicles(owner_id,status)`, index không gian `vehicles` (GiST) nếu dùng PostGIS nearby; kiểm `EXPLAIN` trên dữ liệu mẫu.
**P6-2. ShedLock** (D7) cho `RentalTimeoutService`, `LocationBatchSyncTask`, `CommissionScheduler`, `TripTimeoutService` (lock Redis hoặc JDBC).
**P6-3. Sửa `LocationBatchSyncTask`.** Tra rental ACTIVE của từng xe để gán `rentalId` thật; bỏ qua xe không có rental; ghi theo batch JDBC; xóa chú thích placeholder.
**P6-4. Cảnh báo trộm.** Chuyển từ Pub/Sub sang Redis Stream + consumer group (mỗi message xử lý một lần); thêm job định kỳ kiểm tra "đứng yên > 10h" độc lập với message; cooldown giữ nguyên.
**P6-5. Mock telemetry.** `matchIfMissing=false`; chỉ bật ở profile `dev`.
**P6-6. Commission.** Mã `orderCode` từ sequence DB; tính hoa hồng bằng `BigDecimal`; job idempotent theo (owner, tháng, năm) đã có unique.
**P6-7. Phân trang.** Chat messages (cursor theo `sentAt`), danh sách rental/notification/report; `mapToDTO` hội thoại chỉ lấy tin cuối + `countUnread`.
**P6-8. Quan sát.** Actuator `health` + readiness (DB, Redis); log có `requestId`; metric cho webhook, rate limit, lỗi lock.

**Kết quả P6 (khác kế hoạch ở các điểm sau):**
- P6-2: mọi `@Scheduled` gom vào `config/ScheduledJobs` với `@SchedulerLock` (JDBC, giờ DB). `TripTimeoutService` vẫn tắt nên không lock.
- P6-4: không dùng Redis Stream. Luật "xa nhà" chạy ngay tại instance nhận vị trí (một lần mỗi vị trí, không còn qua Pub/Sub), nên không cần consumer group. Luật "đứng yên > 10h" là job định kỳ có lock, đọc ZSET `alert:last-moved`, chỉ xét xe RENTED, mỗi đợt đứng yên cảnh báo một lần; luật này cũng bắt được xe mất tín hiệu.
- P6-6: tính hoa hồng bằng BigDecimal đã có từ P2 (`RentalPricing.percentOf`).
- P6-7: rentals/reports chưa phân trang (danh sách theo người dùng còn nhỏ). Tìm xe trống bỏ N+1, dùng một truy vấn theo đúng luật chồng lấn của V4.
- EAGER → LAZY: mọi `@ManyToOne` LAZY + `@JsonIgnore`, `default_batch_fetch_size=50`. `@ElementCollection` ảnh vẫn EAGER. Open-in-view vẫn bật (mapper DTO chạy ở controller): tắt nó là việc của P7.

---

### P7 — Chất lượng code và test (liên tục, 3 ngày)

- Tách `AuthServiceImpl` (đăng ký / đăng nhập / OTP / reset / OAuth) và `RentalServiceImpl` (tạo / vòng đời / tracking / pricing).
- Gom `ensureRentalViewer`/`ensureRentalOwnerOrAdmin` vào một component dùng chung; thay tên đầy đủ bằng `import`; thay `RuntimeException` bằng exception domain; bỏ ép kiểu `(OtpServiceImpl)` bằng cách thêm phương thức vào interface.
- Bổ sung test còn thiếu: `VehicleSlotReservation`, `TripBooking`, chat/WebSocket, coupon, upload, rate limit, JWT; test hợp đồng JSON.
- Thêm Checkstyle/Spotless + `-Werror` cho cảnh báo phổ biến; JaCoCo, ngưỡng 60% cho package `service`, `security`, `domain`.
- CI: cache Docker image, chạy `verify` trên PR, thêm bước OWASP dependency-check hoặc `mvn versions` định kỳ.

**Kết quả P7 (khác kế hoạch ở các điểm sau):**
- Tách: OAuth ra `OAuthLoginServiceImpl` (AuthServiceImpl 643 → 288 dòng), tracking ra `RentalTrackingServiceImpl`; dùng chung `AuthTokenIssuer`, `RentalAccessGuard`, `CouponRules` (trước đây kiểm tra coupon bị lặp ở hai nơi). Logic checkout PayOS chuyển từ controller vào `CommissionCheckoutService`.
- Open-in-view đã tắt: `ResponseMapper` nạp profile/xe theo id, theo lô. Các service Trip/Admin/Commission/Notification/Report có `@Transactional` mức class.
- Không thêm Checkstyle: thay bằng `-Xlint:all` + `failOnWarning` (đã sửa hết 36 cảnh báo). Spotless (2026-12-17) kiểm tra import thừa, thứ tự import theo quy ước dự án (khác → `java` → static), khoảng trắng cuối dòng, chạy ở pha `validate`; sửa bằng `./mvnw spotless:apply`. Không định dạng lại phần còn lại của code.
- CI không cache Docker image (Testcontainers kéo image nhanh trên runner); thay OWASP dependency-check (cần NVD API key) bằng Dependabot hằng tuần. ESLint frontend đã thêm (2026-12-17): `frontend/eslint.config.js`, CI chạy `npm run lint` (0 lỗi, 74 cảnh báo, ngưỡng 100). Luật "React Compiler" của react-hooks v7 để mức cảnh báo. Lint bắt được lỗi thật: `AdminDashboard` gọi `loadCommissions` không tồn tại (đã sửa thành `loadRevenues`). `npm ci` trước đó lỗi ERESOLVE (react-leaflet-cluster đòi @react-leaflet/core 3, react-leaflet 4 dùng 2): thêm `frontend/.npmrc` với `legacy-peer-deps=true`.
- Coverage hiện tại: service 65%, service.impl 64%, security 81%, domain 98%.
- Lỗi thật phát hiện khi viết test: hóa đơn hoa hồng không tồn tại/không thuộc mình trả 500; số điện thoại chủ xe lộ công khai qua `/vehicles`; API thông báo trả kèm toàn bộ hồ sơ người nhận; duyệt/hủy chuyến của người khác trả 400 thay vì 403; đánh giá được tạo cho đơn chưa hoàn thành; validate coupon phân biệt chữ hoa/thường.

## 3. Ma trận phát hiện → task

| Phát hiện | Task |
|---|---|
| WS-01/02/05 | P1-1, P1-2, P1-3 |
| WS-03 | P1-4 |
| AUTH-06, AUTH-10 | P1-5, P1-6 |
| DBK-01..05, DBK-07 | P2-1, P2-2, P2-6 |
| DBK-06, PAY-07 | P2-3 |
| Coupon `usedCount` | P2-4 |
| DB-04 (ghế, `@Version`) | P2-5 |
| DB-02, OPS-05 | P3-1, P3-2 |
| AUTH-13 | P3-3 |
| OPS-07 (`@Valid`) | P3-4 |
| RL-01..03, AUTH-07/14/15 | P4-1..P4-4 |
| Đổi email không OTP | P4-5 |
| Đăng ký OWNER tự do | P5 |
| DBK-08/DB-06 (index) | P6-1 |
| OPS-04 (lock job) | P6-2 |
| DB-05 | P6-3 |
| THFT-01..03 | P6-4 |
| OPS-03 | P6-5 |
| Clean code, test thiếu | P7 |

## 4. Rủi ro khi thực hiện

- **Migration EXCLUDE** có thể thất bại nếu dữ liệu hiện có đã chồng lấn → có script tiền kiểm và hướng dẫn xử lý tay trước.
- **Đổi sang DTO và tách topic WebSocket** làm vỡ frontend → làm cùng lúc với thay đổi `frontend/src/services`, có cờ tương thích trong 1 sprint nếu cần.
- **Chuyển JWT** có thể đăng xuất mọi người dùng → giữ đọc được token cũ đến hết hạn.
- **Docker không có trên máy dev** → dựa CI; không merge khi CI chưa xanh.

## 5. Breaking changes cho client

1. `/topic/vehicles` → `/topic/vehicle/{id}`; STOMP bắt buộc `Authorization`.
2. `POST /tracking/location` cần `X-Device-Key` hoặc JWT.
3. `POST /trip-posts/chat/conversations` bỏ `myUserId`.
4. Response rental/vehicle/payment/profile đổi sang DTO (bỏ trường nhạy cảm).
5. Thuê < 60 phút trả 400; giá thuê lẻ thay đổi theo `RentalPricing`.
6. JWT: access ngắn + refresh; `PUT /profiles/me` không đổi email/SĐT trực tiếp.
7. Đăng ký OWNER qua duyệt.

## 6. Ước lượng

P0 0.5 · P1 2 · P2 3–4 · P3 2–3 · P4 2–3 · P5 1–2 · P6 3 · P7 3 → khoảng **17–21 ngày công** cho một người; có thể rút còn ~12 ngày nếu chạy song song P1/P2 và P3/P4.
