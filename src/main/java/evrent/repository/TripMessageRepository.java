package evrent.repository;

import evrent.entity.TripMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TripMessageRepository extends JpaRepository<TripMessage, UUID> {

    // Lấy tin nhắn theo conversation, ẩn tin đã xóa (cho user thường)
    List<TripMessage> findByConversationIdAndIsDeletedFalseOrderBySentAtAsc(UUID conversationId);

    /** Newest page of a conversation (caller reverses to chronological order). */
    List<TripMessage> findByConversationIdAndIsDeletedFalseOrderBySentAtDesc(UUID conversationId, Pageable page);

    /** Page of messages strictly older than a cursor. */
    List<TripMessage> findByConversationIdAndIsDeletedFalseAndSentAtBeforeOrderBySentAtDesc(
            UUID conversationId, LocalDateTime before, Pageable page);

    Optional<TripMessage> findFirstByConversationIdAndIsDeletedFalseOrderBySentAtDesc(UUID conversationId);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE TripMessage m SET m.isRead = true WHERE m.conversationId = :convId " +
           "AND m.senderId <> :userId AND m.isRead = false")
    int markReadFor(@Param("convId") UUID conversationId, @Param("userId") UUID userId);

    // Lấy TẤT CẢ tin nhắn kể cả đã xóa (cho Admin xử lý tranh chấp)
    List<TripMessage> findByConversationIdOrderBySentAtAsc(UUID conversationId);

    // Đếm tin chưa đọc của user trong 1 conversation
    @Query("SELECT COUNT(m) FROM TripMessage m WHERE m.conversationId = :convId " +
           "AND m.senderId != :userId AND m.isRead = false AND m.isDeleted = false")
    long countUnread(@Param("convId") UUID conversationId, @Param("userId") UUID userId);

    // Tổng tin chưa đọc của user trên toàn hệ thống
    @Query("SELECT COUNT(m) FROM TripMessage m JOIN TripConversation c ON m.conversationId = c.id " +
           "WHERE (c.participant1Id = :userId OR c.participant2Id = :userId) " +
           "AND m.senderId != :userId AND m.isRead = false AND m.isDeleted = false")
    long countTotalUnread(@Param("userId") UUID userId);
}
