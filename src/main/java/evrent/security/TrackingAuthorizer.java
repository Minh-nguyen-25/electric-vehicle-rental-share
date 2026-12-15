package evrent.security;

import evrent.entity.Profile;
import evrent.entity.Vehicle;
import evrent.exception.ResourceNotFoundException;
import evrent.exception.UnauthorizedException;
import evrent.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Authenticates GPS location pushes. A push is accepted when either
 * (1) the X-Device-Key header matches the vehicle's stored device key hash, or
 * (2) the caller is authenticated by JWT as the vehicle owner or an admin.
 */
@Component
@RequiredArgsConstructor
public class TrackingAuthorizer {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String KEY_PREFIX = "evk_";

    private final VehicleRepository vehicleRepository;
    private final SecurityUtils securityUtils;

    @Transactional(readOnly = true)
    public void authorizeLocationPush(UUID vehicleId, String deviceKey) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with id: " + vehicleId));

        if (deviceKey != null && !deviceKey.isBlank()) {
            if (vehicle.getDeviceKeyHash() == null || !MessageDigest.isEqual(
                    vehicle.getDeviceKeyHash().getBytes(StandardCharsets.US_ASCII),
                    sha256Hex(deviceKey).getBytes(StandardCharsets.US_ASCII))) {
                throw new UnauthorizedException("Device key không hợp lệ cho xe này.");
            }
            return;
        }

        if (!isAuthenticated()) {
            throw new UnauthorizedException("Thiếu X-Device-Key hoặc token xác thực.");
        }
        if (!securityUtils.isAdmin() && !vehicle.getOwnerId().equals(securityUtils.currentProfileId())) {
            throw new AccessDeniedException("Bạn không có quyền gửi vị trí cho xe này.");
        }
    }

    /** Issues (or rotates) the device key of a vehicle; returns the plaintext key once. */
    @Transactional
    public String issueDeviceKey(UUID vehicleId) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with id: " + vehicleId));
        if (!securityUtils.isAdmin() && !vehicle.getOwnerId().equals(securityUtils.currentProfileId())) {
            throw new AccessDeniedException("Bạn không có quyền quản lý thiết bị của xe này.");
        }
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String key = KEY_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        vehicle.setDeviceKeyHash(sha256Hex(key));
        vehicleRepository.save(vehicle);
        return key;
    }

    private boolean isAuthenticated() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof Profile;
    }

    static String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
