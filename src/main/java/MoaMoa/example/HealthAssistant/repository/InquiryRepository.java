package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.board.Inquiry;
import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface InquiryRepository extends JpaRepository<Inquiry, Long> {
    Page<Inquiry> findAllByAuthor(User author, Pageable pageable);
}
