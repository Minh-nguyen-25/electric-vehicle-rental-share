package evrent.controller;

import evrent.dto.response.ProfileResponse;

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
    public ResponseEntity<ApiResponse<ProfileResponse>> getCurrentProfile() {
        Profile profile = profileService.getProfileById(securityUtils.currentProfileId());
        return ResponseEntity.ok(ApiResponse.success(ProfileResponse.from(profile)));
    }

    @PutMapping("/me")
    public ResponseEntity<ApiResponse<ProfileResponse>> updateCurrentProfile(
            @Valid @RequestBody UpdateProfileRequest request) {
        Profile updated = profileService.updateProfile(securityUtils.currentProfileId(), request);
        return ResponseEntity.ok(ApiResponse.success(ProfileResponse.from(updated), "Profile updated successfully"));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ProfileResponse>>> getAllProfiles() {
        List<Profile> profiles = profileService.getAllProfiles();
        return ResponseEntity.ok(ApiResponse.success(profiles.stream().map(ProfileResponse::from).toList()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProfileResponse>> getProfileById(@PathVariable UUID id) {
        Profile profile = profileService.getProfileById(id);
        return ResponseEntity.ok(ApiResponse.success(ProfileResponse.from(profile)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ProfileResponse>> updateProfileById(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateProfileRequest request) {
        securityUtils.requireAdmin();
        Profile updated = profileService.updateProfile(id, request);
        return ResponseEntity.ok(ApiResponse.success(ProfileResponse.from(updated), "Profile updated successfully"));
    }
}
