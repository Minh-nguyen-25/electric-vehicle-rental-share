package evrent.repository;

import evrent.entity.TripConversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TripConversationRepository extends JpaRepository<TripConversation, UUID> {

    @Query("SELECT c FROM TripConversation c WHERE c.postId = :postId " +
           "AND ((c.participant1Id = :userId) OR (c.participant2Id = :userId))")
    List<TripConversation> findByPostIdAndUserId(@Param("postId") UUID postId,
                                                  @Param("userId") UUID userId);

    @Query("SELECT c FROM TripConversation c WHERE " +
           "(c.participant1Id = :userId OR c.participant2Id = :userId) " +
           "ORDER BY c.updatedAt DESC")
    List<TripConversation> findAllByUserId(@Param("userId") UUID userId);

    @Query("SELECT c FROM TripConversation c WHERE c.postId = :postId " +
           "AND ((c.participant1Id = :user1 AND c.participant2Id = :user2) " +
           "OR (c.participant1Id = :user2 AND c.participant2Id = :user1))")
    Optional<TripConversation> findExisting(@Param("postId") UUID postId,
                                             @Param("user1") UUID user1,
                                             @Param("user2") UUID user2);
}
