package evrent.service.impl;

import evrent.dto.TripMessageDTO;
import evrent.entity.Profile;
import evrent.entity.TripConversation;
import evrent.entity.TripMessage;
import evrent.repository.ProfileRepository;
import evrent.repository.TripConversationRepository;
import evrent.repository.TripMessageRepository;
import evrent.security.ChatAccessGuard;
import evrent.security.SecurityUtils;
import evrent.service.TripMessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class TripMessageServiceImpl implements TripMessageService {

    private final TripMessageRepository messageRepository;
    private final TripConversationRepository conversationRepository;
    private final ProfileRepository profileRepository;
    private final SecurityUtils securityUtils;
    private final SimpMessagingTemplate messagingTemplate;
    private final ChatAccessGuard chatAccessGuard;

    @Override
    @Transactional
    public TripMessageDTO sendMessage(TripMessageDTO dto) {
        UUID senderId = securityUtils.currentProfileId();
        
        // Cập nhật updatedAt cho conversation
        TripConversation conv = chatAccessGuard.requireParticipant(dto.getConversationId());
        conv.setUpdatedAt(LocalDateTime.now());
        conversationRepository.save(conv);

        // Lưu tin nhắn
        TripMessage msg = TripMessage.builder()
                .conversationId(dto.getConversationId())
                .senderId(senderId)
                .messageType(dto.getMessageType())
                .content(dto.getContent())
                .mediaUrl(dto.getMediaUrl())
                .mediaThumbnailUrl(dto.getMediaThumbnailUrl())
                .latitude(dto.getLatitude())
                .longitude(dto.getLongitude())
                .bookingId(dto.getBookingId())
                .build();
        msg = messageRepository.save(msg);

        // Map to Response
        Profile sender = profileRepository.findById(senderId).orElse(null);
        UUID recipientId = senderId.equals(conv.getParticipant1Id()) ? conv.getParticipant2Id() : conv.getParticipant1Id();
        TripMessageDTO responseDto = TripMessageDTO.builder()
                .id(msg.getId())
                .conversationId(msg.getConversationId())
                .senderId(msg.getSenderId())
                .recipientId(recipientId)
                .senderName(sender != null ? sender.getFullName() : "Unknown")
                .senderAvatar(sender != null ? sender.getAvatarUrl() : null)
                .messageType(msg.getMessageType())
                .content(msg.getContent())
                .mediaUrl(msg.getMediaUrl())
                .mediaThumbnailUrl(msg.getMediaThumbnailUrl())
                .latitude(msg.getLatitude())
                .longitude(msg.getLongitude())
                .bookingId(msg.getBookingId())
                .sentAt(msg.getSentAt())
                .isRead(msg.getIsRead())
                .build();

        // Broadcast trực tiếp qua STOMP (không qua Redis nữa để tránh độ trễ)
        try {
            // 1. Broadcast vào cuộc trò chuyện để cả hai bên nhận
            messagingTemplate.convertAndSend("/topic/chat/" + msg.getConversationId(), responseDto);
            log.info("[STOMP] Broadcast to /topic/chat/{}", msg.getConversationId());
            
            // 2. Gửi notification riêng cho người nhận (inbox badge)
            if (recipientId != null) {
                messagingTemplate.convertAndSend("/topic/user/" + recipientId + "/chat", responseDto);
                log.info("[STOMP] Inbox notification to user {}", recipientId);
            }
        } catch (Exception e) {
            log.error("Lỗi khi broadcast STOMP message: {}", e.getMessage());
        }

        return responseDto;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TripMessageDTO> getMessages(UUID conversationId, LocalDateTime before, int limit) {
        chatAccessGuard.requireParticipant(conversationId);
        Pageable page = PageRequest.of(0, Math.min(Math.max(limit, 1), 200));
        List<TripMessage> msgs = new ArrayList<>(before == null
                ? messageRepository.findByConversationIdAndIsDeletedFalseOrderBySentAtDesc(conversationId, page)
                : messageRepository.findByConversationIdAndIsDeletedFalseAndSentAtBeforeOrderBySentAtDesc(conversationId, before, page));
        Collections.reverse(msgs);
        List<TripMessageDTO> dtos = new ArrayList<>();
        for (TripMessage msg : msgs) {
            Profile sender = msg.getSender() != null ? msg.getSender() : profileRepository.findById(msg.getSenderId()).orElse(null);
            dtos.add(TripMessageDTO.builder()
                    .id(msg.getId())
                    .conversationId(msg.getConversationId())
                    .senderId(msg.getSenderId())
                    .senderName(sender != null ? sender.getFullName() : "Unknown")
                    .senderAvatar(sender != null ? sender.getAvatarUrl() : null)
                    .messageType(msg.getMessageType())
                    .content(msg.getContent())
                    .mediaUrl(msg.getMediaUrl())
                    .mediaThumbnailUrl(msg.getMediaThumbnailUrl())
                    .latitude(msg.getLatitude())
                    .longitude(msg.getLongitude())
                    .bookingId(msg.getBookingId())
                    .sentAt(msg.getSentAt())
                    .isRead(msg.getIsRead())
                    .build());
        }
        return dtos;
    }
}
