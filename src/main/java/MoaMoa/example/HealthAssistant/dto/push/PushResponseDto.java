package MoaMoa.example.HealthAssistant.dto.push;

import lombok.*;
import java.time.LocalDateTime;

/**
 * 푸시 알림 응답 DTO (서버 → 관리자)
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PushResponseDto {

    private Long pushId;
    private String title;
    private String body;
    private String targetType;
    private String targetValue;
    private String status;
    private Integer sentCount;
    private Integer failedCount;
    private LocalDateTime scheduledAt;
    private LocalDateTime sentAt;
    private String createdBy;
    private LocalDateTime createdAt;
}
