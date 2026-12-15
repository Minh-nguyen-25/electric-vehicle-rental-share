package evrent.controller;

import evrent.enums.RateLimitType;

import evrent.annotation.RateLimit;

import evrent.dto.LocationTrackingRequest;
import evrent.dto.LocationTrackingResponse;
import evrent.security.TrackingAuthorizer;
import evrent.service.LocationTrackingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/tracking")
@RequiredArgsConstructor
public class LocationTrackingController {

    private final LocationTrackingService locationTrackingService;
    private final TrackingAuthorizer trackingAuthorizer;

    /**
     * POST /tracking/location
     * Nhận tọa độ GPS từ thiết bị xe (header X-Device-Key) hoặc từ chủ xe/admin (JWT).
     */
    @RateLimit(key = "tracking", limit = 300, periodSeconds = 60, type = RateLimitType.IP_AND_ENDPOINT)
    @PostMapping("/location")
    public ResponseEntity<LocationTrackingResponse> receiveLocation(
            @RequestHeader(value = "X-Device-Key", required = false) String deviceKey,
            @Valid @RequestBody LocationTrackingRequest request) {
        trackingAuthorizer.authorizeLocationPush(request.getVehicleId(), deviceKey);
        LocationTrackingResponse response = locationTrackingService.processLocation(request);
        return ResponseEntity.ok(response);
    }
}
