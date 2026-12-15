package evrent.repository;

import evrent.entity.CommissionInvoice;
import evrent.enums.CommissionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CommissionInvoiceRepository extends JpaRepository<CommissionInvoice, UUID> {
    List<CommissionInvoice> findByMonthAndYear(int month, int year);
    List<CommissionInvoice> findByOwnerId(UUID ownerId);
    Optional<CommissionInvoice> findByOwnerIdAndMonthAndYear(UUID ownerId, int month, int year);
    List<CommissionInvoice> findByStatus(CommissionStatus status);
    Optional<CommissionInvoice> findByOrderCode(Long orderCode);

    @Query(value = "select nextval('commission_order_code_seq')", nativeQuery = true)
    long nextOrderCode();
}
