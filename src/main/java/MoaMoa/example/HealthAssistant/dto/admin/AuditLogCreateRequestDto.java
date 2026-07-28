package MoaMoa.example.HealthAssistant.dto.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Schema(description = "감사 로그 생성 요청 DTO (CRUD+X 통합)")
public class AuditLogCreateRequestDto {

    @NotBlank(message = "모듈 코드는 필수입니다.")
    private String moduleCode; // 예: A-01, A-04, A-07, A-10

    @NotBlank(message = "모듈 이름은 필수입니다.")
    private String moduleName; // 예: 사용자 관리, 시스템 설정

    @NotBlank(message = "작업 유형은 필수입니다.")
    private String actionType; // 예: 메뉴 접근 (READ), 공지사항 등록 (CREATE)

    private String targetType;
    private String targetId;
    private String targetName;
    private String before;
    private String after;
    private String summary;
    private String memo;
    private String relatedPath;
    private String requestMethod;
    private String requestPath;
    private String operator;
    private String operatorEmail;
}
