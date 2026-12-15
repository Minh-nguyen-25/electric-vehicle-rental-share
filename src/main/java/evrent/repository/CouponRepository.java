package evrent.repository;

import evrent.entity.Coupon;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface CouponRepository extends JpaRepository<Coupon, UUID> {
    Optional<Coupon> findByCodeAndIsActiveTrue(String code);

    Optional<Coupon> findByCode(String code);

    /** Atomically takes one use of the coupon; returns 0 when no use is left. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Coupon c SET c.usedCount = c.usedCount + 1 "
            + "WHERE c.id = :id AND (c.maxUses IS NULL OR c.maxUses <= 0 OR c.usedCount < c.maxUses)")
    int tryConsume(@Param("id") UUID id);

    /** Gives one use back (never below zero). */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Coupon c SET c.usedCount = c.usedCount - 1 WHERE c.code = :code AND c.usedCount > 0")
    int releaseUse(@Param("code") String code);
}
