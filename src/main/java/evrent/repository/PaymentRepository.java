package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import evrent.entity.Payment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Optional<Payment> findByRentalId(UUID rentalId);
    Optional<Payment> findByReferenceCode(String referenceCode);
    List<Payment> findByUserId(UUID userId);
}
