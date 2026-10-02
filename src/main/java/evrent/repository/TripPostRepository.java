package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import evrent.entity.TripPost;
import evrent.enums.TripPostStatus;
import evrent.enums.TripPostType;
import evrent.enums.TripVehicleType;
import evrent.enums.GenderPreference;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface TripPostRepository extends JpaRepository<TripPost, UUID> {

    List<TripPost> findByAuthorId(UUID authorId);

    List<TripPost> findByStatus(TripPostStatus status);

    List<TripPost> findByStatusAndDepartureTimeAfterOrderByDepartureTimeAsc(
            TripPostStatus status, LocalDateTime now);

    // Tìm kiếm lộ trình nhiều chặng: điểm đi phải nằm TRƯỚC điểm đến trên route_string
    @Query("SELECT t FROM TripPost t WHERE t.status <> 'CANCELLED' " +
           "AND LOWER(t.routeString) LIKE CONCAT('%', :origin, '%') " +
           "AND LOWER(t.routeString) LIKE CONCAT('%', :destination, '%') " +
           "AND LOCATE(:origin, LOWER(t.routeString)) < LOCATE(:destination, LOWER(t.routeString)) " +
           "ORDER BY t.createdAt DESC")
    List<TripPost> searchByRoute(@Param("origin") String origin,
                                 @Param("destination") String destination,
                                 @Param("now") LocalDateTime now);

    // Tìm bài đăng đã quá giờ khởi hành mà vẫn OPEN → cần chuyển EXPIRED
    @Query("SELECT t FROM TripPost t WHERE t.status = 'OPEN' AND t.departureTime < :now")
    List<TripPost> findExpiredPosts(@Param("now") LocalDateTime now);

    // Lọc nâng cao — hiển thị TẤT CẢ bài trừ CANCELLED, sắp xếp mới nhất lên đầu
    @Query("SELECT t FROM TripPost t WHERE t.status <> 'CANCELLED' " +
           "AND (:postType IS NULL OR t.postType = :postType) " +
           "AND (:vehicleType IS NULL OR t.vehicleType = :vehicleType) " +
           "AND (:genderPref IS NULL OR t.genderPreference = :genderPref OR t.genderPreference = 'ALL') " +
           "ORDER BY t.createdAt DESC")
    List<TripPost> findWithFilters(@Param("now") LocalDateTime now,
                                   @Param("postType") TripPostType postType,
                                   @Param("vehicleType") TripVehicleType vehicleType,
                                   @Param("genderPref") GenderPreference genderPref);
}
