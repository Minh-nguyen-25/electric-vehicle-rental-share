package evrent.repository;

import evrent.entity.OwnerApplication;
import evrent.enums.OwnerApplicationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OwnerApplicationRepository extends JpaRepository<OwnerApplication, UUID> {
    boolean existsByApplicantIdAndStatus(UUID applicantId, OwnerApplicationStatus status);

    List<OwnerApplication> findByApplicantIdOrderByCreatedAtDesc(UUID applicantId);

    List<OwnerApplication> findByStatusOrderByCreatedAtAsc(OwnerApplicationStatus status);

    List<OwnerApplication> findAllByOrderByCreatedAtDesc();
}
