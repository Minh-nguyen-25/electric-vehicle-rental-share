package evrent.controller;

import jakarta.validation.Valid;

import evrent.dto.TripPostRequest;
import evrent.dto.TripPostResponse;
import evrent.enums.GenderPreference;
import evrent.enums.TripPostType;
import evrent.enums.TripVehicleType;
import evrent.service.TripPostService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/trip-posts")
@RequiredArgsConstructor
public class TripPostController {

    private final TripPostService tripPostService;

    @PostMapping
    public ResponseEntity<TripPostResponse> createPost(@Valid @RequestBody TripPostRequest request) {
        return ResponseEntity.ok(tripPostService.createPost(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<TripPostResponse> updatePost(@PathVariable UUID id, @Valid @RequestBody TripPostRequest request) {
        return ResponseEntity.ok(tripPostService.updatePost(id, request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TripPostResponse> getPost(@PathVariable UUID id) {
        return ResponseEntity.ok(tripPostService.getPost(id));
    }

    @GetMapping("/search")
    public ResponseEntity<List<TripPostResponse>> searchPosts(
            @RequestParam(required = false) String origin,
            @RequestParam(required = false) String destination,
            @RequestParam(required = false) TripPostType postType,
            @RequestParam(required = false) TripVehicleType vehicleType,
            @RequestParam(required = false) GenderPreference genderPref) {
        return ResponseEntity.ok(tripPostService.searchPosts(origin, destination, postType, vehicleType, genderPref));
    }

    @GetMapping("/me")
    public ResponseEntity<List<TripPostResponse>> getMyPosts() {
        return ResponseEntity.ok(tripPostService.getMyPosts());
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<Void> cancelPost(@PathVariable UUID id) {
        tripPostService.cancelPost(id);
        return ResponseEntity.ok().build();
    }
}
