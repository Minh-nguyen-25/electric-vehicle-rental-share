package evrent.controller;

import evrent.dto.TripLocationPointDTO;
import evrent.dto.TripLocationShareDTO;
import evrent.service.TripLocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/trip-locations")
@RequiredArgsConstructor
public class TripLocationController {

    private final TripLocationService locationService;

    // --- Private API (dành cho User) ---
    @PostMapping("/share/{bookingId}")
    public ResponseEntity<TripLocationShareDTO> generateShareLink(@PathVariable UUID bookingId) {
        return ResponseEntity.ok(locationService.generateShareLink(bookingId));
    }

    @PostMapping("/log/{bookingId}")
    public ResponseEntity<Void> logLocation(
            @PathVariable UUID bookingId,
            @RequestParam Double latitude,
            @RequestParam Double longitude) {
        locationService.logLocation(bookingId, latitude, longitude);
        return ResponseEntity.ok().build();
    }

    // --- Public API (dành cho người nhà) ---
    @GetMapping("/public/{token}")
    public ResponseEntity<TripLocationShareDTO> getShareInfo(@PathVariable String token) {
        return ResponseEntity.ok(locationService.getShareInfo(token));
    }

    @GetMapping("/public/{token}/points")
    public ResponseEntity<List<TripLocationPointDTO>> getSharedLocations(@PathVariable String token) {
        return ResponseEntity.ok(locationService.getSharedLocations(token));
    }
}
