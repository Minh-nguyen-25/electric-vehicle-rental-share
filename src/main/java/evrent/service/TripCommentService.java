package evrent.service;

import evrent.dto.TripCommentDTO;

import java.util.List;
import java.util.UUID;

public interface TripCommentService {
    TripCommentDTO addComment(UUID postId, String content);
    void deleteComment(UUID commentId);
    List<TripCommentDTO> getCommentsByPost(UUID postId);
}
