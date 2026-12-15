package evrent.controller;

import evrent.dto.CreateTripCommentRequest;
import evrent.dto.TripCommentDTO;
import evrent.dto.TripReportDTO;
import evrent.dto.TripReviewDTO;
import evrent.service.TripCommentService;
import evrent.service.TripReportService;
import evrent.service.TripReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/trip-interactions")
@RequiredArgsConstructor
public class TripInteractionController {

    private final TripCommentService commentService;
    private final TripReviewService reviewService;
    private final TripReportService reportService;

    // --- Comments ---
    @PostMapping("/posts/{postId}/comments")
    public ResponseEntity<TripCommentDTO> addComment(@PathVariable UUID postId, @Valid @RequestBody CreateTripCommentRequest request) {
        return ResponseEntity.ok(commentService.addComment(postId, request.content().strip()));
    }

    @GetMapping("/posts/{postId}/comments")
    public ResponseEntity<List<TripCommentDTO>> getComments(@PathVariable UUID postId) {
        return ResponseEntity.ok(commentService.getCommentsByPost(postId));
    }

    @DeleteMapping("/comments/{commentId}")
    public ResponseEntity<Void> deleteComment(@PathVariable UUID commentId) {
        commentService.deleteComment(commentId);
        return ResponseEntity.ok().build();
    }

    // --- Reviews ---
    @PostMapping("/reviews")
    public ResponseEntity<TripReviewDTO> createReview(@Valid @RequestBody TripReviewDTO request) {
        return ResponseEntity.ok(reviewService.createReview(request));
    }

    @GetMapping("/users/{userId}/reviews")
    public ResponseEntity<List<TripReviewDTO>> getUserReviews(@PathVariable UUID userId) {
        return ResponseEntity.ok(reviewService.getUserReviews(userId));
    }

    @GetMapping("/users/{userId}/rating")
    public ResponseEntity<Double> getUserRating(@PathVariable UUID userId) {
        return ResponseEntity.ok(reviewService.getUserAverageRating(userId));
    }

    // --- Reports ---
    @PostMapping("/reports")
    public ResponseEntity<TripReportDTO> createReport(@Valid @RequestBody TripReportDTO request) {
        return ResponseEntity.ok(reportService.createReport(request));
    }

    @GetMapping("/reports/me")
    public ResponseEntity<List<TripReportDTO>> getMyReports() {
        return ResponseEntity.ok(reportService.getMyReports());
    }
}
