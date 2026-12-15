package evrent.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import evrent.enums.GenderPreference;
import evrent.enums.TripPostStatus;
import evrent.enums.TripPostType;
import evrent.enums.TripVehicleType;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "trip_posts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TripPost {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id", insertable = false, updatable = false)
    private Profile author;

    @Enumerated(EnumType.STRING)
    @Column(name = "post_type", nullable = false)
    private TripPostType postType;

    // --- Điểm xuất phát ---
    @Column(name = "origin_name", nullable = false)
    private String originName;

    @Column(name = "origin_address")
    private String originAddress;

    @Column(name = "origin_lat")
    private Double originLat;

    @Column(name = "origin_lng")
    private Double originLng;

    // --- Điểm kết thúc ---
    @Column(name = "destination_name", nullable = false)
    private String destinationName;

    @Column(name = "destination_address")
    private String destinationAddress;

    @Column(name = "destination_lat")
    private Double destinationLat;

    @Column(name = "destination_lng")
    private Double destinationLng;

    // --- Lộ trình nhiều chặng ---
    @Column(name = "waypoints", columnDefinition = "TEXT")
    private String waypoints; // JSON: [{"name":"Hà Nam","lat":...,"lng":...}, ...]

    @Column(name = "route_string", columnDefinition = "TEXT")
    private String routeString; // Chuẩn hóa lowercase bỏ dấu: "nam dinh->ha nam->phu xuyen->ha noi"

    // --- Thời gian & Phương tiện ---
    @Column(name = "departure_time", nullable = false)
    private LocalDateTime departureTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type")
    private TripVehicleType vehicleType;

    @Column(name = "vehicle_description")
    private String vehicleDescription; // "VinFast VF5, biển 30A-123.45"

    // --- Ghế & Chi phí ---
    @Column(name = "total_seats", nullable = false)
    private Integer totalSeats;

    @Column(name = "available_seats", nullable = false)
    private Integer availableSeats;

    /** Optimistic lock: concurrent seat changes on the same post cannot both commit. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "estimated_cost")
    private Long estimatedCost; // VNĐ/người

    @Column(name = "cost_note")
    private String costNote; // "Chia đôi tiền xăng"

    // --- Yêu cầu & Quy định ---
    @Column(name = "luggage_allowance")
    private String luggageAllowance;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender_preference")
    @Builder.Default
    private GenderPreference genderPreference = GenderPreference.ALL;

    @Column(name = "driver_gender")
    private String driverGender;

    @Column(name = "ride_rules", columnDefinition = "TEXT")
    private String rideRules; // JSON: ["Không hút thuốc", "Đeo khẩu trang"]

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    // --- Trạng thái ---
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private TripPostStatus status = TripPostStatus.OPEN;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (updatedAt == null) updatedAt = LocalDateTime.now();
        if (status == null) status = TripPostStatus.OPEN;
        if (genderPreference == null) genderPreference = GenderPreference.ALL;
        if (availableSeats == null) availableSeats = totalSeats;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
