package MoaMoa.example.HealthAssistant.dto.push;

import lombok.*;
import java.time.LocalDateTime;

/**
 * 푸시 알림 요청 DTO (관리자 → 서버)
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PushRequestDto {

    private String title;       // 알림 제목
    private String body;        // 알림 본문
    private String targetType;  // ALL, ROLE, USER
    private String targetValue; // 대상 값 (역할명 또는 유저 이메일)
    private LocalDateTime scheduledAt; // 예약 시간 (null이면 즉시 발송)
}
