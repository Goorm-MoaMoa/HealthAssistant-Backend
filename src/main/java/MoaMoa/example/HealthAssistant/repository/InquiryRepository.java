package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.board.Inquiry;
import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface InquiryRepository extends JpaRepository<Inquiry, Long> {
    Page<Inquiry> findAllByAuthor(User author, Pageable pageable);

    long countByAuthor_UserId(UUID userId);

    @Query("SELECT i.author.userId, COUNT(i) FROM Inquiry i GROUP BY i.author.userId")
    List<Object[]> countGroupedByAuthorId();

    @Modifying
    @Query("DELETE FROM Inquiry i WHERE i.author.userId = :userId")
    void deleteByAuthorUserId(@Param("userId") UUID userId);
}
