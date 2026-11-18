package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.board.InquiryComment;
import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface InquiryCommentRepository extends JpaRepository<InquiryComment, Long> {
    long countByAdmin_UserId(UUID userId);

    @Query("SELECT ic.admin.userId, COUNT(ic) FROM InquiryComment ic GROUP BY ic.admin.userId")
    List<Object[]> countGroupedByAdminId();

    @Modifying
    @Query("DELETE FROM InquiryComment ic WHERE ic.inquiry.inquiryId IN (SELECT i.inquiryId FROM Inquiry i WHERE i.author.userId = :userId)")
    void deleteByInquiryAuthorUserId(@Param("userId") UUID userId);

    @Modifying
    @Query("UPDATE InquiryComment ic SET ic.admin = :successor WHERE ic.admin.userId = :targetUserId")
    int reassignAdmin(@Param("targetUserId") UUID targetUserId, @Param("successor") User successor);
}
