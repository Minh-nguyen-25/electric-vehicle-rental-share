package evrent.controller;

import evrent.annotation.RateLimit;
import evrent.dto.TripConversationDTO;
import evrent.dto.TripMessageDTO;
import evrent.enums.RateLimitType;
import evrent.enums.TripMessageType;
import evrent.exception.BadRequestException;
import evrent.security.ChatAccessGuard;
import evrent.service.FileUploadService;
import evrent.service.TripConversationService;
import evrent.service.TripMessageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/trip-posts/chat")
@RequiredArgsConstructor
public class TripChatController {

    private final TripConversationService conversationService;
    private final TripMessageService messageService;
    private final FileUploadService fileUploadService;
    private final ChatAccessGuard chatAccessGuard;

    /** Loại tin nhắn client được phép gửi; BOOKING_* chỉ do hệ thống tạo. */
    private static final Set<TripMessageType> CLIENT_MESSAGE_TYPES =
            EnumSet.of(TripMessageType.TEXT, TripMessageType.IMAGE, TripMessageType.VIDEO, TripMessageType.LOCATION);

    @RateLimit(key = "chat-upload", limit = 30, periodSeconds = 600, type = RateLimitType.USER)
    @PostMapping("/upload")
    public ResponseEntity<String> uploadMedia(
            @RequestParam("conversationId") UUID conversationId,
            @RequestParam("file") MultipartFile file) {
        chatAccessGuard.requireParticipant(conversationId);
        String url = fileUploadService.uploadChatMedia(conversationId, file);
        return ResponseEntity.ok(url);
    }

    @GetMapping("/conversations")
    public ResponseEntity<List<TripConversationDTO>> getMyConversations() {
        return ResponseEntity.ok(conversationService.getMyConversations());
    }

    @PostMapping("/conversations")
    public ResponseEntity<TripConversationDTO> getOrCreateConversation(
            @RequestParam("postId") UUID postId,
            @RequestParam("otherUserId") UUID otherUserId) {
        // Người gọi luôn là user hiện tại (lấy từ JWT); tham số myUserId cũ bị bỏ qua.
        return ResponseEntity.ok(conversationService.getOrCreateConversation(postId, otherUserId));
    }

    @GetMapping("/conversations/{conversationId}/messages")
    public ResponseEntity<List<TripMessageDTO>> getMessages(
            @PathVariable UUID conversationId,
            @RequestParam(value = "before", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime before,
            @RequestParam(value = "limit", defaultValue = "50") int limit) {
        return ResponseEntity.ok(messageService.getMessages(conversationId, before, limit));
    }

    @RateLimit(key = "chat-message", limit = 60, periodSeconds = 60, type = RateLimitType.USER)
    @PostMapping("/messages")
    public ResponseEntity<TripMessageDTO> sendMessage(@Valid @RequestBody TripMessageDTO messageDTO) {
        TripMessageType type = messageDTO.getMessageType() != null ? messageDTO.getMessageType() : TripMessageType.TEXT;
        if (!CLIENT_MESSAGE_TYPES.contains(type)) {
            throw new BadRequestException("Loại tin nhắn không hợp lệ.");
        }
        messageDTO.setMessageType(type);
        messageDTO.setBookingId(null);
        return ResponseEntity.ok(messageService.sendMessage(messageDTO));
    }

    @PatchMapping("/conversations/{conversationId}/read")
    public ResponseEntity<Void> markAsRead(@PathVariable UUID conversationId) {
        conversationService.markAsRead(conversationId);
        return ResponseEntity.ok().build();
    }
}
