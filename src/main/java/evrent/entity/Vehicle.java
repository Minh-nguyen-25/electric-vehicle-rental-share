package evrent.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import evrent.enums.VehicleStatus;
import evrent.enums.VehicleType;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.locationtech.jts.geom.Point;

@Entity
@Table(name = "vehicles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    /** SHA-256 hex of the GPS device key; never serialized. */
    @JsonIgnore
    @Column(name = "device_key_hash", length = 64)
    private String deviceKeyHash;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id", insertable = false, updatable = false)
    private Profile owner;

    @Column(nullable = false)
    private String brand;

    @Column(nullable = false)
    private String model;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type")
    private VehicleType vehicleType;

    private Integer year;

    @Column(name = "seats")
    private Integer seats;

    @Column(name = "frame_number", nullable = false)
    private String frameNumber;

    @Column(name = "engine_number", nullable = false)
    private String engineNumber;

    @Column(name = "plate_number", nullable = false)
    private String plateNumber;

    @Column(name = "battery_capacity")
    private Double batteryCapacity;

    @Column(name = "range_km")
    private Integer rangeKm;

    @Column(name = "daily_rate", nullable = false)
    private Long dailyRate;

    @Column(name = "hourly_rate", nullable = false)
    private Long hourlyRate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VehicleStatus status;

    @Column(name = "condition_notes", columnDefinition = "TEXT")
    private String conditionNotes;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "pickup_address")
    private String pickupAddress;

    @Column(name = "image_url", columnDefinition = "TEXT")
    private String imageUrl; // Kept for backward compatibility / cover image

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "vehicle_images", joinColumns = @JoinColumn(name = "vehicle_id"))
    @Column(name = "image_url", columnDefinition = "TEXT")
    @Builder.Default
    private List<String> images = new ArrayList<>();

    @Column(name = "current_lat")
    private Double currentLat;

    @Column(name = "current_lng")
    private Double currentLng;
    
    @Column(name = "home_lat")
    private Double homeLat;

    @Column(name = "home_lng")
    private Double homeLng;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(name = "location", columnDefinition = "geometry(Point, 4326)")
    private Point location;

    @Transient
    private Double distanceKm;

    @Column(name = "current_location_updated_at")
    private LocalDateTime currentLocationUpdatedAt;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (updatedAt == null) updatedAt = LocalDateTime.now();
        if (status == null) status = VehicleStatus.AVAILABLE;
        if (vehicleType == null) vehicleType = VehicleType.CAR;
        if (brand == null) brand = "";
        if (model == null) model = "";
        if (seats == null) seats = 2;
        if (frameNumber == null) frameNumber = "";
        if (engineNumber == null) engineNumber = "";
        if (plateNumber == null) plateNumber = "";
        if (dailyRate == null) dailyRate = 0L;
        if (hourlyRate == null) hourlyRate = 0L;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
