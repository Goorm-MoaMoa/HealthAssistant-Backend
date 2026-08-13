package MoaMoa.example.HealthAssistant.dto.admin;

import lombok.*;
import java.time.LocalDateTime;

/**
 * 에러 로그 응답 DTO
 * Admin Web (AdminErrors.tsx)에서 표시할 데이터 형식
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ErrorLogDto {

    private Long errorId;
    private String errorCode;
    private String errorType;
    private String message;
    private String stackTrace;
    private String requestMethod;
    private String requestPath;
    private String requestIp;
    private String userAgent;
    private String userEmail;
    private String severity;
    private String status;
    private String assignedTo;
    private String memo;
    private LocalDateTime resolvedAt;
    private LocalDateTime createdAt;
}
