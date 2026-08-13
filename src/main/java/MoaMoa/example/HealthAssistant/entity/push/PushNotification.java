package MoaMoa.example.HealthAssistant.entity.push;

import MoaMoa.example.HealthAssistant.entity.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 푸시 알림 Entity
 * 관리자가 작성한 푸시 알림의 발송 기록을 저장합니다.
 */
@Entity
@Table(name = "push_notifications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PushNotification extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "push_id")
    private Long pushId;

    @Column(name = "title", nullable = false, length = 200)
    private String title; // 알림 제목

    @Column(name = "body", columnDefinition = "TEXT", nullable = false)
    private String body; // 알림 본문

    @Column(name = "target_type", nullable = false, length = 20)
    private String targetType; // ALL: 전체 발송, ROLE: 역할별, USER: 개별 사용자

    @Column(name = "target_value", length = 255)
    private String targetValue; // targetType에 따른 대상 값 (역할명 또는 유저 ID)

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "PENDING"; // PENDING, SENT, FAILED

    @Column(name = "sent_count")
    @Builder.Default
    private Integer sentCount = 0; // 발송 성공 건수

    @Column(name = "failed_count")
    @Builder.Default
    private Integer failedCount = 0; // 발송 실패 건수

    @Column(name = "scheduled_at")
    private LocalDateTime scheduledAt; // 예약 발송 시간 (NULL이면 즉시 발송)

    @Column(name = "sent_at")
    private LocalDateTime sentAt; // 실제 발송 완료 시간

    @Column(name = "created_by", nullable = false, length = 100)
    private String createdBy; // 작성 관리자 이메일
}
