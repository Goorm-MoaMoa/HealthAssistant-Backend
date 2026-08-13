package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.push.PushNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PushNotificationRepository extends JpaRepository<PushNotification, Long> {

    // 발송 이력 최신순 조회 (페이징)
    Page<PushNotification> findAllByOrderByCreatedAtDesc(Pageable pageable);

    // 상태별 조회
    Page<PushNotification> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);

    // 예약 발송 대상 조회 (PENDING 상태이면서 scheduledAt이 현재 시간 이전인 것)
    List<PushNotification> findByStatusAndScheduledAtBefore(String status, java.time.LocalDateTime now);
}
