package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.analysis.CoachingMessage;
import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CoachingMessageRepository extends JpaRepository<CoachingMessage, UUID> {

    /** 특정 유저의 코칭 메시지를 최신순으로 조회 */
    List<CoachingMessage> findByUserOrderByCreatedAtDesc(User user);

    /** 특정 유저의 가장 최근 코칭 메시지 1건 */
    Optional<CoachingMessage> findTopByUserOrderByCreatedAtDesc(User user);
}
