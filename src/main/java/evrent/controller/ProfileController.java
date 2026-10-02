package evrent.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import evrent.dto.ApiResponse;
import evrent.dto.UpdateProfileRequest;
import evrent.entity.Profile;
import evrent.security.SecurityUtils;
import evrent.service.ProfileService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/profiles")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;
    private final SecurityUtils securityUtils;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<Profile>> getCurrentProfile() {
        Profile profile = profileService.getProfileById(securityUtils.currentProfileId());
        return ResponseEntity.ok(ApiResponse.success(profile));
    }

    @PutMapping("/me")
    public ResponseEntity<ApiResponse<Profile>> updateCurrentProfile(
            @Valid @RequestBody UpdateProfileRequest request) {
        Profile updated = profileService.updateProfile(securityUtils.currentProfileId(), request);
        return ResponseEntity.ok(ApiResponse.success(updated, "Profile updated successfully"));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<Profile>>> getAllProfiles() {
        List<Profile> profiles = profileService.getAllProfiles();
        return ResponseEntity.ok(ApiResponse.success(profiles));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Profile>> getProfileById(@PathVariable UUID id) {
        Profile profile = profileService.getProfileById(id);
        return ResponseEntity.ok(ApiResponse.success(profile));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Profile>> updateProfileById(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateProfileRequest request) {
        securityUtils.requireAdmin();
        Profile updated = profileService.updateProfile(id, request);
        return ResponseEntity.ok(ApiResponse.success(updated, "Profile updated successfully"));
    }
}
