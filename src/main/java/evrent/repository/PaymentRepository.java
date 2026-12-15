package evrent.repository;

import evrent.entity.Payment;
import evrent.enums.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    /** Rows of a rental, oldest first: the primary payment, then any duplicate transfers flagged for refund. */
    List<Payment> findAllByRentalIdOrderByCreatedAtAsc(UUID rentalId);

    /** The primary payment: the oldest row that is not a refund record, else the oldest row. */
    default Optional<Payment> findByRentalId(UUID rentalId) {
        List<Payment> rows = findAllByRentalIdOrderByCreatedAtAsc(rentalId);
        return rows.stream().filter(p -> p.getStatus() != PaymentStatus.REFUND_REQUIRED)
                .findFirst().or(() -> rows.stream().findFirst());
    }

    /** Row-locking lookup used by the bank webhook so concurrent transfers for one payment serialize. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.referenceCode = :referenceCode")
    Optional<Payment> findByReferenceCodeForUpdate(@Param("referenceCode") String referenceCode);

    Optional<Payment> findByTransactionId(String transactionId);

    Optional<Payment> findByReferenceCode(String referenceCode);
    List<Payment> findByUserId(UUID userId);
}
