package evrent.repository;

import evrent.entity.Profile;
import evrent.enums.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProfileRepository extends JpaRepository<Profile, UUID> {
    Optional<Profile> findByPhone(String phone);
    Optional<Profile> findByEmail(String email);
    Optional<Profile> findByAuthProviderAndProviderId(String authProvider, String providerId);
    boolean existsByPhone(String phone);
    boolean existsByEmail(String email);
    boolean existsByPhoneAndIdNot(String phone, UUID id);
    boolean existsByEmailAndIdNot(String email, UUID id);
    
    List<Profile> findByRole(Role role);
    long countByRole(Role role);
    long countByRoleAndCreatedAtBetween(Role role, LocalDateTime from, LocalDateTime to);
    List<Profile> findByBannedTrue();
}
