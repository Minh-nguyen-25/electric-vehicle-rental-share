package evrent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import evrent.entity.TripComment;

import java.util.List;
import java.util.UUID;

@Repository
public interface TripCommentRepository extends JpaRepository<TripComment, UUID> {

    List<TripComment> findByPostIdOrderByCreatedAtAsc(UUID postId);

    long countByPostId(UUID postId);
}
