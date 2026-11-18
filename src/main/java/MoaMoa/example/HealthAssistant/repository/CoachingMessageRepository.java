package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.analysis.CoachingMessage;
import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CoachingMessageRepository extends JpaRepository<CoachingMessage, UUID> {

    /** 전체 코칭 메시지 최신순 페이징 조회 (관리자용) */
    Page<CoachingMessage> findAllByOrderByCreatedAtDesc(Pageable pageable);

    /** 특정 유저의 코칭 메시지를 최신순으로 조회 */
    List<CoachingMessage> findByUserOrderByCreatedAtDesc(User user);

    /** 특정 유저의 가장 최근 코칭 메시지 1건 */
    Optional<CoachingMessage> findTopByUserOrderByCreatedAtDesc(User user);

    @Query("SELECT cm.user.userId, COUNT(cm) FROM CoachingMessage cm GROUP BY cm.user.userId")
    List<Object[]> countGroupedByUserId();

    @Modifying
    @Query("""
            DELETE FROM CoachingMessage cm
            WHERE cm.user.userId = :userId
               OR cm.analysisResult IN (SELECT ar FROM AnalysisResult ar WHERE ar.user.userId = :userId)
               OR cm.fatigueRecord IN (SELECT fr FROM FatigueRecord fr WHERE fr.user.userId = :userId)
            """)
    void deleteAllRelatedToUser(@Param("userId") UUID userId);
}
