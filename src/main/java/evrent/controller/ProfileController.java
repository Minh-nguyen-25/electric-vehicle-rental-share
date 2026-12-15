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
    private final evrent.service.ContactChangeService contactChangeService;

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

    @PostMapping("/me/contact-change")
    @evrent.annotation.RateLimit(key = "contact-change", limit = 3, periodSeconds = 600, type = evrent.enums.RateLimitType.USER)
    public ResponseEntity<ApiResponse<Object>> startContactChange(@Valid @RequestBody evrent.dto.ContactChangeRequest request) {
        contactChangeService.start(request);
        return ResponseEntity.ok(ApiResponse.success(null, "Mã xác nhận đã được gửi tới email. Mã có hiệu lực 10 phút."));
    }

    @PostMapping("/me/contact-change/confirm")
    @evrent.annotation.RateLimit(key = "contact-change-confirm", limit = 10, periodSeconds = 600, type = evrent.enums.RateLimitType.USER)
    public ResponseEntity<ApiResponse<ProfileResponse>> confirmContactChange(
            @Valid @RequestBody evrent.dto.ContactChangeConfirmRequest request) {
        return ResponseEntity.ok(ApiResponse.success(ProfileResponse.from(contactChangeService.confirm(request.code())),
                "Đã cập nhật thông tin liên hệ."));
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
