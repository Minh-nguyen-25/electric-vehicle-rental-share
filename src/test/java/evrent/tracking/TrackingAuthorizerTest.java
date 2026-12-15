package evrent.tracking;

import evrent.entity.Profile;
import evrent.entity.Vehicle;
import evrent.enums.Role;
import evrent.exception.ResourceNotFoundException;
import evrent.exception.UnauthorizedException;
import evrent.repository.VehicleRepository;
import evrent.security.SecurityUtils;
import evrent.security.TrackingAuthorizer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TrackingAuthorizerTest {

    private VehicleRepository vehicleRepository;
    private TrackingAuthorizer authorizer;
    private Vehicle vehicle;
    private Profile owner;

    @BeforeEach
    void setUp() {
        vehicleRepository = mock(VehicleRepository.class);
        authorizer = new TrackingAuthorizer(vehicleRepository, new SecurityUtils());
        owner = profile(Role.OWNER);
        vehicle = new Vehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setOwnerId(owner.getId());
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private Profile profile(Role role) {
        Profile p = new Profile();
        p.setId(UUID.randomUUID());
        p.setRole(role);
        return p;
    }

    private void login(Profile p) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(p, null, List.of()));
    }

    @Test
    void anonymousWithoutKeyIsUnauthorized() {
        assertThrows(UnauthorizedException.class, () -> authorizer.authorizeLocationPush(vehicle.getId(), null));
    }

    @Test
    void unknownVehicleIsNotFound() {
        assertThrows(ResourceNotFoundException.class, () -> authorizer.authorizeLocationPush(UUID.randomUUID(), "x"));
    }

    @Test
    void otherUserJwtIsForbiddenOwnerAndAdminAllowed() {
        login(profile(Role.OWNER));
        assertThrows(AccessDeniedException.class, () -> authorizer.authorizeLocationPush(vehicle.getId(), null));
        login(owner);
        assertDoesNotThrow(() -> authorizer.authorizeLocationPush(vehicle.getId(), null));
        login(profile(Role.ADMIN));
        assertDoesNotThrow(() -> authorizer.authorizeLocationPush(vehicle.getId(), null));
    }

    @Test
    void issuedDeviceKeyAuthenticatesOnlyItsVehicle() {
        login(owner);
        String key = authorizer.issueDeviceKey(vehicle.getId());
        assertNotEquals(key, vehicle.getDeviceKeyHash(), "only the hash may be stored");
        SecurityContextHolder.clearContext();

        assertDoesNotThrow(() -> authorizer.authorizeLocationPush(vehicle.getId(), key));
        assertThrows(UnauthorizedException.class, () -> authorizer.authorizeLocationPush(vehicle.getId(), key + "x"));

        // Rotation invalidates the previous key
        login(owner);
        String rotated = authorizer.issueDeviceKey(vehicle.getId());
        SecurityContextHolder.clearContext();
        assertThrows(UnauthorizedException.class, () -> authorizer.authorizeLocationPush(vehicle.getId(), key));
        assertDoesNotThrow(() -> authorizer.authorizeLocationPush(vehicle.getId(), rotated));
    }

    @Test
    void vehicleWithoutKeyRejectsAnyKey() {
        assertThrows(UnauthorizedException.class, () -> authorizer.authorizeLocationPush(vehicle.getId(), "evk_guess"));
    }

    @Test
    void nonOwnerCannotIssueKey() {
        login(profile(Role.OWNER));
        assertThrows(AccessDeniedException.class, () -> authorizer.issueDeviceKey(vehicle.getId()));
    }
}
