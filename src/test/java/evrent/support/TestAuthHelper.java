package evrent.support;

import evrent.entity.Profile;
import evrent.enums.Role;
import evrent.repository.ProfileRepository;
import evrent.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class TestAuthHelper {

    private final ProfileRepository profileRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public TestAuthHelper(
            ProfileRepository profileRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.profileRepository = profileRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public Profile createUser(Role role, boolean emailVerified, boolean isVerified, boolean banned) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Profile profile = Profile.builder()
                .role(role)
                .fullName("Test " + role.name() + " " + suffix)
                .phone("09" + Math.abs(suffix.hashCode() % 100_000_000))
                .email("test-" + role.name().toLowerCase() + "-" + suffix + "@evrent.test")
                .passwordHash(passwordEncoder.encode("TestPass@123"))
                .authProvider("LOCAL")
                .emailVerified(emailVerified)
                .isVerified(isVerified)
                .banned(banned)
                .banReason(banned ? "Policy violation" : null)
                .build();
        return profileRepository.save(profile);
    }

    public Profile createVerifiedRenter() {
        return createUser(Role.USER, true, true, false);
    }

    public Profile createVerifiedOwner() {
        Profile owner = createUser(Role.OWNER, true, true, false);
        owner.setBankName("MB");
        owner.setBankAccountNumber("0123456789");
        owner.setBankAccountOwner(owner.getFullName().toUpperCase());
        return profileRepository.save(owner);
    }

    public Profile createAdmin() {
        return createUser(Role.ADMIN, true, true, false);
    }

    public String bearerToken(Profile profile) {
        return "Bearer " + jwtService.generateToken(profile);
    }
}
