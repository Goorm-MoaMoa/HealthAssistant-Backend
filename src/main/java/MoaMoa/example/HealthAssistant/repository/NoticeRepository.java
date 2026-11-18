package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.board.Notice;
import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface NoticeRepository extends JpaRepository<Notice, Long> {
    long countByAuthor_UserId(UUID userId);

    @Query("SELECT n.author.userId, COUNT(n) FROM Notice n GROUP BY n.author.userId")
    List<Object[]> countGroupedByAuthorId();

    @Modifying
    @Query("UPDATE Notice n SET n.author = :successor WHERE n.author.userId = :targetUserId")
    int reassignAuthor(@Param("targetUserId") UUID targetUserId, @Param("successor") User successor);
}
