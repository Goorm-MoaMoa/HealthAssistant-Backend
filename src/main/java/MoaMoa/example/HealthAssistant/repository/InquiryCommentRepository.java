package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.board.InquiryComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface InquiryCommentRepository extends JpaRepository<InquiryComment, Long> {
}
