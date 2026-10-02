package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import evrent.entity.UserProvider;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserProviderRepository extends JpaRepository<UserProvider, UUID> {
    Optional<UserProvider> findByProviderAndProviderId(String provider, String providerId);
    List<UserProvider> findByProfileId(UUID profileId);
    boolean existsByProfileIdAndProvider(UUID profileId, String provider);
}
