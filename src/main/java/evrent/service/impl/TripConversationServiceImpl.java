package evrent.service.impl;

import evrent.dto.TripConversationDTO;
import evrent.dto.TripMessageDTO;
import evrent.entity.Profile;
import evrent.entity.TripConversation;
import evrent.entity.TripMessage;
import evrent.repository.ProfileRepository;
import evrent.repository.TripConversationRepository;
import evrent.repository.TripMessageRepository;
import evrent.security.SecurityUtils;
import evrent.service.TripConversationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TripConversationServiceImpl implements TripConversationService {

    private final TripConversationRepository conversationRepository;
    private final TripMessageRepository messageRepository;
    private final ProfileRepository profileRepository;
    private final evrent.repository.TripPostRepository postRepository;
    private final SecurityUtils securityUtils;

    @Override
    @Transactional
    public TripConversationDTO getOrCreateConversation(UUID postId, UUID userId1, UUID userId2) {
        TripConversation conversation = conversationRepository.findExisting(postId, userId1, userId2)
                .orElseGet(() -> {
                    TripConversation newConv = TripConversation.builder()
                            .postId(postId)
                            .participant1Id(userId1)
                            .participant2Id(userId2)
                            .build();
                    return conversationRepository.save(newConv);
                });
        return mapToDTO(conversation, securityUtils.currentProfileId());
    }

    @Override
    public List<TripConversationDTO> getMyConversations() {
        UUID userId = securityUtils.currentProfileId();
        List<TripConversation> conversations = conversationRepository.findAllByUserId(userId);
        List<TripConversationDTO> dtos = new ArrayList<>();
        for (TripConversation c : conversations) {
            dtos.add(mapToDTO(c, userId));
        }
        return dtos;
    }

    @Override
    @Transactional
    public void markAsRead(UUID conversationId) {
        UUID currentUserId = securityUtils.currentProfileId();
        List<TripMessage> unreadMsgs = messageRepository.findByConversationIdAndIsDeletedFalseOrderBySentAtAsc(conversationId).stream()
                .filter(m -> !m.getSenderId().equals(currentUserId) && !m.getIsRead())
                .toList();

        for (TripMessage msg : unreadMsgs) {
            msg.setIsRead(true);
        }
        if (!unreadMsgs.isEmpty()) {
            messageRepository.saveAll(unreadMsgs);
        }
    }

    private TripConversationDTO mapToDTO(TripConversation conversation, UUID currentUserId) {
        UUID otherUserId = conversation.getParticipant1Id().equals(currentUserId) ? conversation.getParticipant2Id() : conversation.getParticipant1Id();
        Profile otherUser = profileRepository.findById(otherUserId).orElse(null);
        
        List<TripMessage> msgs = messageRepository.findByConversationIdAndIsDeletedFalseOrderBySentAtAsc(conversation.getId());
        TripMessageDTO lastMsgDto = null;
        if (!msgs.isEmpty()) {
            TripMessage lastMsg = msgs.get(msgs.size() - 1);
            Profile sender = lastMsg.getSender() != null ? lastMsg.getSender() : profileRepository.findById(lastMsg.getSenderId()).orElse(null);
            
            lastMsgDto = TripMessageDTO.builder()
                    .id(lastMsg.getId())
                    .conversationId(lastMsg.getConversationId())
                    .senderId(lastMsg.getSenderId())
                    .senderName(sender != null ? sender.getFullName() : "Unknown")
                    .senderAvatar(sender != null ? sender.getAvatarUrl() : null)
                    .messageType(lastMsg.getMessageType())
                    .content(lastMsg.getContent())
                    .mediaUrl(lastMsg.getMediaUrl())
                    .sentAt(lastMsg.getSentAt())
                    .isRead(lastMsg.getIsRead())
                    .build();
        }

        long unreadCount = messageRepository.countUnread(conversation.getId(), currentUserId);
        
        // Fetch post author to determine if current user is driver
        evrent.entity.TripPost post = postRepository.findById(conversation.getPostId()).orElse(null);

        return TripConversationDTO.builder()
                .id(conversation.getId())
                .postId(conversation.getPostId())
                .postAuthorId(post != null ? post.getAuthorId() : null)
                .otherUserId(otherUserId)
                .otherUserName(otherUser != null ? otherUser.getFullName() : "Unknown")
                .otherUserAvatar(otherUser != null ? otherUser.getAvatarUrl() : null)
                .bookingId(conversation.getBookingId())
                .lastMessage(lastMsgDto)
                .unreadCount(unreadCount)
                .updatedAt(conversation.getUpdatedAt())
                .build();
    }
}
