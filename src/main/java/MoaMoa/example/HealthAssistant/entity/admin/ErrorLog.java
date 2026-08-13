package MoaMoa.example.HealthAssistant.entity.admin;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * 에러(실패) 로그 집중 관리 Entity
 * 백엔드에서 발생하는 모든 예외/에러를 DB에 저장하여
 * 어드민 웹(AdminErrors.tsx)에서 관리할 수 있게 합니다.
 */
@Entity
@Table(name = "error_logs", indexes = {
        @Index(name = "idx_error_severity", columnList = "severity"),
        @Index(name = "idx_error_status", columnList = "status"),
        @Index(name = "idx_error_created_at", columnList = "created_at")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ErrorLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "error_id")
    private Long errorId;

    @Column(name = "error_code", nullable = false, length = 30)
    private String errorCode; // AUTH_FAIL, DB_ERROR, API_TIMEOUT, VALIDATION_ERROR 등

    @Column(name = "error_type", nullable = false, length = 100)
    private String errorType; // 예외 클래스명 (NullPointerException, AccessDeniedException 등)

    @Column(name = "message", columnDefinition = "TEXT")
    private String message; // 에러 메시지

    @Column(name = "stack_trace", columnDefinition = "TEXT")
    private String stackTrace; // 스택 트레이스 (최대 3000자로 잘라 저장)

    @Column(name = "request_method", length = 10)
    private String requestMethod; // GET, POST, PUT, DELETE

    @Column(name = "request_path", length = 255)
    private String requestPath; // 에러 발생 API 경로

    @Column(name = "request_ip", length = 50)
    private String requestIp; // 요청자 IP 주소

    @Column(name = "user_agent", length = 500)
    private String userAgent; // 브라우저/클라이언트 정보

    @Column(name = "user_email", length = 100)
    private String userEmail; // 요청 유저 이메일 (인증된 경우)

    @Column(name = "severity", nullable = false, length = 20)
    private String severity; // LOW, MEDIUM, HIGH, CRITICAL

    @Column(name = "status", nullable = false, length = 20)
    private String status; // NEW, INVESTIGATING, RESOLVED

    @Column(name = "assigned_to", length = 100)
    private String assignedTo; // 담당자 이메일

    @Column(name = "memo", columnDefinition = "TEXT")
    private String memo; // 처리 메모

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt; // 해결 일시

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.status == null) {
            this.status = "NEW";
        }
    }
}
