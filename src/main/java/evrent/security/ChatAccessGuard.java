package evrent.security;

import evrent.entity.TripConversation;
import evrent.exception.BadRequestException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.TripConversationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Single place that decides whether the current user may access a ride-sharing conversation. */
@Component
@RequiredArgsConstructor
public class ChatAccessGuard {

    private final TripConversationRepository conversationRepository;
    private final SecurityUtils securityUtils;

    public TripConversation requireParticipant(UUID conversationId) {
        if (conversationId == null) {
            throw new BadRequestException("conversationId là bắt buộc.");
        }
        TripConversation conv = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy cuộc trò chuyện."));
        UUID me = securityUtils.currentProfileId();
        if (!me.equals(conv.getParticipant1Id()) && !me.equals(conv.getParticipant2Id())) {
            throw new AccessDeniedException("Bạn không thuộc cuộc trò chuyện này.");
        }
        return conv;
    }
}
