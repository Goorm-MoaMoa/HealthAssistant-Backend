package MoaMoa.example.HealthAssistant.entity.admin;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "audit_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "audit_id")
    private Long auditId;

    @Column(name = "module_code", nullable = false, length = 20)
    private String moduleCode; // 예: A-01, A-04, A-07, A-10

    @Column(name = "module_name", nullable = false, length = 100)
    private String moduleName; // 예: 로그인 및 인증, 공지사항 관리

    @Column(name = "action_type", nullable = false, length = 50)
    private String actionType; // 예: 메뉴 접근 (READ), 공지사항 등록 (CREATE)

    @Column(name = "target_type", length = 50)
    private String targetType; // 예: 공지사항, 사용자 계정, 메뉴

    @Column(name = "target_id", length = 100)
    private String targetId; // 예: NOTICE-1, USER-123

    @Column(name = "target_name", columnDefinition = "TEXT")
    private String targetName; // 예: 서비스 점검 공지사항, 홍길동

    @Column(name = "before_value", columnDefinition = "TEXT")
    private String beforeValue; // 변경 전 상태값

    @Column(name = "after_value", columnDefinition = "TEXT")
    private String afterValue; // 변경 후 상태값

    @Column(name = "summary", columnDefinition = "TEXT")
    private String summary; // 한 줄 요약

    @Column(name = "operator_email", nullable = false, length = 100)
    private String operatorEmail; // 작업자 이메일

    @Column(name = "operator_name", length = 100)
    private String operatorName; // 작업자 이름/닉네임

    @Column(name = "ip_address", length = 50)
    private String ipAddress; // IP 주소

    @Column(name = "client_info", length = 255)
    private String clientInfo; // 브라우저/클라이언트 정보

    @Column(name = "request_method", length = 10)
    private String requestMethod; // GET, POST, PUT, DELETE

    @Column(name = "request_path", columnDefinition = "TEXT")
    private String requestPath; // /api/admin/users, /admin/notices

    @Column(name = "result", nullable = false, length = 20)
    private String result; // 성공, 실패, 진행 중

    @Column(name = "memo", columnDefinition = "TEXT")
    private String memo; // 메모/사유

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.result == null) {
            this.result = "성공";
        }
    }
}
