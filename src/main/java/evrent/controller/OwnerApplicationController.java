package evrent.controller;

import evrent.annotation.RateLimit;
import evrent.dto.ApiResponse;
import evrent.dto.OwnerApplicationRequest;
import evrent.dto.ReviewDecisionRequest;
import evrent.dto.response.OwnerApplicationResponse;
import evrent.enums.OwnerApplicationStatus;
import evrent.enums.RateLimitType;
import evrent.service.OwnerApplicationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class OwnerApplicationController {

    private final OwnerApplicationService service;

    @PostMapping("/owner-applications")
    @RateLimit(key = "owner-application", limit = 5, periodSeconds = 3600, type = RateLimitType.USER)
    public ResponseEntity<ApiResponse<OwnerApplicationResponse>> apply(@Valid @RequestBody OwnerApplicationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(service.apply(request), "Đã gửi hồ sơ, vui lòng chờ quản trị viên duyệt."));
    }

    @GetMapping("/owner-applications/me")
    public ResponseEntity<ApiResponse<List<OwnerApplicationResponse>>> mine() {
        return ResponseEntity.ok(ApiResponse.success(service.mine()));
    }

    @GetMapping("/admin/owner-applications")
    public ResponseEntity<ApiResponse<List<OwnerApplicationResponse>>> list(
            @RequestParam(required = false) OwnerApplicationStatus status) {
        return ResponseEntity.ok(ApiResponse.success(service.list(status)));
    }

    @PostMapping("/admin/owner-applications/{id}/approve")
    public ResponseEntity<ApiResponse<OwnerApplicationResponse>> approve(
            @PathVariable UUID id, @Valid @RequestBody(required = false) ReviewDecisionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.approve(id, request != null ? request.note() : null),
                "Đã duyệt hồ sơ chủ xe."));
    }

    @PostMapping("/admin/owner-applications/{id}/reject")
    public ResponseEntity<ApiResponse<OwnerApplicationResponse>> reject(
            @PathVariable UUID id, @Valid @RequestBody ReviewDecisionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.reject(id, request.note()), "Đã từ chối hồ sơ."));
    }
}
