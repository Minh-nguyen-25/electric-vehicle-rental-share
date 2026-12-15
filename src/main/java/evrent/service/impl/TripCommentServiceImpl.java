package evrent.service.impl;

import evrent.dto.TripCommentDTO;
import evrent.entity.Profile;
import evrent.entity.TripComment;
import evrent.entity.TripPost;
import evrent.exception.BadRequestException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.ProfileRepository;
import evrent.repository.TripCommentRepository;
import evrent.repository.TripPostRepository;
import evrent.security.SecurityUtils;
import evrent.service.NotificationService;
import evrent.service.TripCommentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class TripCommentServiceImpl implements TripCommentService {

    private final TripCommentRepository commentRepository;
    private final TripPostRepository postRepository;
    private final ProfileRepository profileRepository;
    private final SecurityUtils securityUtils;
    private final NotificationService notificationService;

    @Override
    @Transactional
    public TripCommentDTO addComment(UUID postId, String content) {
        UUID userId = securityUtils.currentProfileId();
        TripPost post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy bài đăng"));

        TripComment comment = TripComment.builder()
                .postId(postId)
                .userId(userId)
                .content(content)
                .build();
        comment = commentRepository.save(comment);

        if (!post.getAuthorId().equals(userId)) {
            notificationService.createNotification(
                    post.getAuthorId(),
                    "Bình luận mới",
                    "Có người vừa bình luận vào bài đăng chuyến đi của bạn.",
                    "TRIP_COMMENT",
                    postId.toString()
            );
        }

        return mapToDTO(comment);
    }

    @Override
    @Transactional
    public void deleteComment(UUID commentId) {
        TripComment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy bình luận"));
        
        if (!securityUtils.isAdmin() && !comment.getUserId().equals(securityUtils.currentProfileId())) {
            throw new BadRequestException("Bạn không có quyền xóa bình luận này");
        }
        commentRepository.delete(comment);
    }

    @Override
    public List<TripCommentDTO> getCommentsByPost(UUID postId) {
        return commentRepository.findByPostIdOrderByCreatedAtAsc(postId).stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    private TripCommentDTO mapToDTO(TripComment comment) {
        Profile user = comment.getUser() != null ? comment.getUser() : profileRepository.findById(comment.getUserId()).orElse(null);
        return TripCommentDTO.builder()
                .id(comment.getId())
                .postId(comment.getPostId())
                .userId(comment.getUserId())
                .userName(user != null ? user.getFullName() : "Unknown")
                .userAvatar(user != null ? user.getAvatarUrl() : null)
                .content(comment.getContent())
                .createdAt(comment.getCreatedAt())
                .build();
    }
}
