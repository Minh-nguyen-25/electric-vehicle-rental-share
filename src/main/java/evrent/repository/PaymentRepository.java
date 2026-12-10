package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import evrent.entity.Payment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    /** Rows of a rental, oldest first: the primary payment, then any duplicate transfers flagged for refund. */
    List<Payment> findAllByRentalIdOrderByCreatedAtAsc(UUID rentalId);

    default Optional<Payment> findByRentalId(UUID rentalId) {
        return findAllByRentalIdOrderByCreatedAtAsc(rentalId).stream().findFirst();
    }

    Optional<Payment> findByTransactionId(String transactionId);

    Optional<Payment> findByReferenceCode(String referenceCode);
    List<Payment> findByUserId(UUID userId);
}
