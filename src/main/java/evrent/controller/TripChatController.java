package evrent.controller;

import evrent.dto.TripConversationDTO;
import evrent.dto.TripMessageDTO;
import evrent.service.FileUploadService;
import evrent.service.TripConversationService;
import evrent.service.TripMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/trip-posts/chat")
@RequiredArgsConstructor
public class TripChatController {

    private final TripConversationService conversationService;
    private final TripMessageService messageService;
    private final FileUploadService fileUploadService;

    @PostMapping("/upload")
    public ResponseEntity<String> uploadMedia(
            @RequestParam("conversationId") UUID conversationId,
            @RequestParam("file") MultipartFile file) {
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
            @RequestParam("otherUserId") UUID otherUserId,
            @RequestParam("myUserId") UUID myUserId) {
        // myUserId can be verified internally, passing just to match interface
        return ResponseEntity.ok(conversationService.getOrCreateConversation(postId, myUserId, otherUserId));
    }

    @GetMapping("/conversations/{conversationId}/messages")
    public ResponseEntity<List<TripMessageDTO>> getMessages(@PathVariable UUID conversationId) {
        return ResponseEntity.ok(messageService.getMessages(conversationId));
    }

    @PostMapping("/messages")
    public ResponseEntity<TripMessageDTO> sendMessage(@RequestBody TripMessageDTO messageDTO) {
        return ResponseEntity.ok(messageService.sendMessage(messageDTO));
    }

    @PatchMapping("/conversations/{conversationId}/read")
    public ResponseEntity<Void> markAsRead(@PathVariable UUID conversationId) {
        conversationService.markAsRead(conversationId);
        return ResponseEntity.ok().build();
    }
}
