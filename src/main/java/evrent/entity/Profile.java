package evrent.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import evrent.enums.Role;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Profile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(unique = true)
    private String phone;

    @Column(unique = true)
    private String email;

    @Column(name = "password_hash")
    @JsonIgnore
    private String passwordHash;

    @Column(name = "auth_provider")
    private String authProvider;

    @Column(name = "provider_id")
    private String providerId;

    @Column(name = "email_verified", nullable = false)
    private Boolean emailVerified;

    @Column(name = "avatar_url", length = 1000)
    private String avatarUrl;

    @Column(name = "cccd_number")
    private String cccdNumber;

    @Column(name = "cccd_issued_date")
    private LocalDate cccdIssuedDate;

    @Column(name = "cccd_issued_place")
    private String cccdIssuedPlace;

    @Column(name = "license_number")
    private String licenseNumber;

    @Column(name = "license_class")
    private String licenseClass;

    @Column(name = "license_issued_date")
    private LocalDate licenseIssuedDate;

    @Column(name = "tax_code")
    private String taxCode;

    @Column(name = "company_name")
    private String companyName;

    @Column(name = "is_verified", nullable = false)
    private Boolean isVerified;

    @Column(name = "cccd_front_path")
    private String cccdFrontPath;

    @Column(name = "cccd_back_path")
    private String cccdBackPath;

    @Column(name = "license_front_path")
    private String licenseFrontPath;

    @Column(name = "license_back_path")
    private String licenseBackPath;

    @Column(name = "bank_name")
    private String bankName;

    @Column(name = "bank_account_number")
    private String bankAccountNumber;

    @Column(name = "bank_account_owner")
    private String bankAccountOwner;

    @Column(name = "gender")
    private String gender;

    @Column(name = "bio", columnDefinition = "TEXT")
    private String bio;

    @Column(name = "social_links", columnDefinition = "TEXT")
    private String socialLinks;

    @Column(name = "trip_completed_count")
    @Builder.Default
    private Integer tripCompletedCount = 0;

    @Column(name = "trip_cancel_count")
    @Builder.Default
    private Integer tripCancelCount = 0;

    @Column(name = "banned", nullable = false)
    @Builder.Default
    private Boolean banned = false;

    /** Embedded in access tokens; incrementing it revokes every token issued before. */
    @JsonIgnore
    @Column(name = "token_version", nullable = false)
    @Builder.Default
    private Integer tokenVersion = 0;

    @Column(name = "ban_reason")
    private String banReason;

    @Column(name = "banned_at")
    private LocalDateTime bannedAt;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (updatedAt == null) updatedAt = LocalDateTime.now();
        if (isVerified == null) isVerified = false;
        if (emailVerified == null) emailVerified = false;
        if (role == null) role = Role.USER;
        if (fullName == null) fullName = "";
        if (phone == null) phone = "";
        if (authProvider == null) authProvider = "LOCAL";
        if (banned == null) banned = false;
        if (tokenVersion == null) tokenVersion = 0;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
