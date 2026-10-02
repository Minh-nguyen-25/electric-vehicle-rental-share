package evrent.controller;

import evrent.dto.LocationTrackingRequest;
import evrent.dto.LocationTrackingResponse;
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

    /**
     * POST /tracking/location
     * Nhận tọa độ GPS từ thiết bị xe hoặc script giả lập.
     * Trả về payload đã được xử lý để simulator có thể xác nhận.
     */
    @PostMapping("/location")
    public ResponseEntity<LocationTrackingResponse> receiveLocation(
            @Valid @RequestBody LocationTrackingRequest request) {
        LocationTrackingResponse response = locationTrackingService.processLocation(request);
        return ResponseEntity.ok(response);
    }
}
