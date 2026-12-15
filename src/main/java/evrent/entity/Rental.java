package evrent.entity;

import jakarta.persistence.*;
import lombok.*;
import evrent.enums.RentalStatus;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "rentals")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Rental {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    private Profile renter;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id", insertable = false, updatable = false)
    private Profile owner;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id", insertable = false, updatable = false)
    private Vehicle vehicle;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalDateTime endTime;

    /** Preparation buffer (minutes) blocked after end_time; see RentalScheduling and V4. */
    @Column(name = "buffer_minutes", nullable = false)
    private Integer bufferMinutes;

    /** When the rental entered AWAITING_PAYMENT; payment timeout counts from here. */
    @Column(name = "awaiting_payment_since")
    private LocalDateTime awaitingPaymentSince;

    @Column(name = "actual_return_time")
    private LocalDateTime actualReturnTime;

    @Column(name = "pickup_location")
    private String pickupLocation;

    @Column(name = "return_location")
    private String returnLocation;

    @Column(name = "total_amount", nullable = false)
    private Long totalAmount;

    @Column(name = "deposit_amount", nullable = false)
    private Long depositAmount;

    @Column(name = "late_fee")
    private Long lateFee;

    @Column(name = "coupon_code")
    private String couponCode;

    @Column(name = "discount_amount")
    private Long discountAmount;

    /** True once this rental took a use of its coupon (rentals before V5 never did). */
    @Column(name = "coupon_counted", nullable = false)
    private Boolean couponCounted;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RentalStatus status;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @org.hibernate.annotations.Formula("(SELECT r.id FROM reviews r WHERE r.rental_id = id LIMIT 1)")
    private UUID reviewId;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (updatedAt == null) updatedAt = LocalDateTime.now();
        if (status == null) status = RentalStatus.PENDING;
        if (startTime == null) startTime = LocalDateTime.now();
        if (endTime == null) endTime = LocalDateTime.now().plusDays(1);
        if (totalAmount == null) totalAmount = 0L;
        if (depositAmount == null) depositAmount = 0L;
        if (discountAmount == null) discountAmount = 0L;
        if (bufferMinutes == null) bufferMinutes = 0;
        if (couponCounted == null) couponCounted = false;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
