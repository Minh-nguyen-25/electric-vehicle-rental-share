package evrent.util;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import evrent.entity.Coupon;
import evrent.entity.Vehicle;
import evrent.enums.DiscountType;
import evrent.enums.VehicleStatus;
import evrent.enums.VehicleType;
import evrent.repository.CouponRepository;
import evrent.repository.VehicleRepository;

import java.time.LocalDateTime;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

    private final JdbcTemplate jdbcTemplate;
    private final VehicleRepository vehicleRepository;
    private final CouponRepository couponRepository;
    private final org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    public static final UUID SAMPLE_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    public static final UUID SAMPLE_OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    public static final UUID SAMPLE_ADMIN_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Override
    public void run(String... args) {
        log.info("Initializing Spring Boot Seed Data for EV Rent Vietnam...");
        try {
            jdbcTemplate.execute("ALTER TABLE vehicles ALTER COLUMN image_url TYPE TEXT;");
        } catch (Exception e) {
            log.warn("Could not alter image_url to TEXT: " + e.getMessage());
        }

        // 1. Seed Profiles bằng Native SQL qua JdbcTemplate (không qua Hibernate Entity Manager)
        String insertProfileSql = """
            INSERT INTO profiles (
                id, role, full_name, phone, email, avatar_url, is_verified, email_verified, auth_provider,
                cccd_number, cccd_issued_date, cccd_issued_place, 
                license_number, license_class, license_issued_date, 
                company_name, tax_code, created_at, updated_at
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
            ON CONFLICT (id) DO NOTHING;
        """;

        // Seed USER
        jdbcTemplate.update(insertProfileSql,
                SAMPLE_USER_ID,
                "USER",
                "Nguyễn Văn An",
                "0988 123 456",
                "user@evrent.local",
                "https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&q=80&w=250",
                true,
                true,
                "LOCAL",
                "001202008888",
                java.sql.Date.valueOf("2021-05-10"),
                "Cục Cảnh Sát QLHC về TTXH",
                "8899776655",
                "B2",
                java.sql.Date.valueOf("2022-08-15"),
                null,
                null
        );

        // Seed OWNER
        jdbcTemplate.update(insertProfileSql,
                SAMPLE_OWNER_ID,
                "OWNER",
                "GreenMotion Partner Fleet",
                "0912 345 678",
                "owner@evrent.local",
                "https://images.unsplash.com/photo-1560250097-0b93528c311a?auto=format&fit=crop&q=80&w=250",
                true,
                true,
                "LOCAL",
                null,
                null,
                null,
                null,
                null,
                null,
                "Công ty TNHH GreenMotion Vietnam",
                "0109988776"
        );

        // Seed ADMIN
        jdbcTemplate.update(insertProfileSql,
                SAMPLE_ADMIN_ID,
                "ADMIN",
                "EV Rent Admin",
                "0900 000 001",
                "admin@evrent.vn",
                null,
                true,
                true,
                "LOCAL",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        // Set passwords
        String adminPasswordHash = passwordEncoder.encode("Admin@123456");
        String userPasswordHash = passwordEncoder.encode("User@123456");
        String ownerPasswordHash = passwordEncoder.encode("Owner@123456");

        jdbcTemplate.update("UPDATE profiles SET password_hash = ? WHERE id = ? AND password_hash IS NULL", adminPasswordHash, SAMPLE_ADMIN_ID);
        jdbcTemplate.update("UPDATE profiles SET password_hash = ? WHERE id = ? AND password_hash IS NULL", userPasswordHash, SAMPLE_USER_ID);
        jdbcTemplate.update("UPDATE profiles SET password_hash = ? WHERE id = ? AND password_hash IS NULL", ownerPasswordHash, SAMPLE_OWNER_ID);

        // 2. Seed Vehicles
        jdbcTemplate.update("UPDATE vehicles SET vehicle_type = 'CAR' WHERE vehicle_type IS NULL");

        // 2. Xóa các xe ảo khỏi DB
        try {
            jdbcTemplate.execute("DELETE FROM vehicles WHERE owner_id = '" + SAMPLE_OWNER_ID.toString() + "'");
        } catch (Exception e) {
            log.warn("Could not delete fake vehicles: " + e.getMessage());
        }

        // 3. Seed Coupons
        if (couponRepository.count() == 0) {
            Coupon c1 = Coupon.builder()
                    .code("GREENEV10")
                    .description("Giảm 10% tối đa 150.000đ cho chuyến thuê xe điện đầu tiên")
                    .discountType(DiscountType.PERCENT)
                    .discountValue(10.0)
                    .minAmount(500000L)
                    .maxDiscount(150000L)
                    .maxUses(500)
                    .validFrom(LocalDateTime.now().minusDays(1))
                    .validUntil(LocalDateTime.now().plusDays(90))
                    .isActive(true)
                    .createdBy(SAMPLE_OWNER_ID)
                    .build();

            Coupon c2 = Coupon.builder()
                    .code("VGREEN50K")
                    .description("Giảm trực tiếp 50.000đ khi thuê từ 200.000đ")
                    .discountType(DiscountType.FIXED)
                    .discountValue(50000.0)
                    .minAmount(200000L)
                    .maxDiscount(50000L)
                    .maxUses(1000)
                    .validFrom(LocalDateTime.now().minusDays(1))
                    .validUntil(LocalDateTime.now().plusDays(60))
                    .isActive(true)
                    .createdBy(SAMPLE_OWNER_ID)
                    .build();

            couponRepository.save(c1);
            couponRepository.save(c2);
        }

        log.info("Spring Boot Seed Data initialized successfully!");
    }
}
