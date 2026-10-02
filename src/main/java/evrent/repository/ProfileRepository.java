package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import evrent.entity.Profile;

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
    
    List<Profile> findByRole(evrent.enums.Role role);
    long countByRole(evrent.enums.Role role);
    long countByRoleAndCreatedAtBetween(evrent.enums.Role role, java.time.LocalDateTime from, java.time.LocalDateTime to);
    List<Profile> findByBannedTrue();
}
