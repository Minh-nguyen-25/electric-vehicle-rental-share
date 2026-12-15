package evrent.entity;

import jakarta.persistence.*;
import lombok.*;
import evrent.enums.TripBookingStatus;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "trip_bookings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TripBooking {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "post_id", nullable = false)
    private UUID postId;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "post_id", insertable = false, updatable = false)
    private TripPost post;

    @Column(name = "passenger_id", nullable = false)
    private UUID passengerId;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "passenger_id", insertable = false, updatable = false)
    private Profile passenger;

    @Column(name = "agreed_price")
    private Long agreedPrice;

    @Column(name = "custom_pickup")
    private String customPickup;

    @Column(name = "custom_pickup_lat")
    private Double customPickupLat;

    @Column(name = "custom_pickup_lng")
    private Double customPickupLng;

    @Column(name = "custom_dropoff")
    private String customDropoff;

    @Column(name = "custom_dropoff_lat")
    private Double customDropoffLat;

    @Column(name = "custom_dropoff_lng")
    private Double customDropoffLng;

    @Column(name = "seats_booked", nullable = false)
    @Builder.Default
    private Integer seatsBooked = 1;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private TripBookingStatus status = TripBookingStatus.REQUESTED;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (updatedAt == null) updatedAt = LocalDateTime.now();
        if (status == null) status = TripBookingStatus.REQUESTED;
        if (seatsBooked == null) seatsBooked = 1;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
