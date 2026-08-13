package MoaMoa.example.HealthAssistant.dto.admin;

import MoaMoa.example.HealthAssistant.entity.admin.AuditLog;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
@Schema(description = "감사 로그 응답 DTO")
public class AuditLogDto {

    private Long id;
    private String moduleCode;
    private String moduleName;
    private String actionType;
    private String targetType;
    private String targetId;
    private String targetName;
    private String before;
    private String after;
    private String summary;
    private String operator;
    private String operatorEmail;
    private String ip;
    private String client;
    private String requestMethod;
    private String requestPath;
    private String result;
    private String memo;
    private LocalDateTime createdAt;

    public static AuditLogDto fromEntity(AuditLog entity) {
        return AuditLogDto.builder()
                .id(entity.getAuditId())
                .moduleCode(entity.getModuleCode())
                .moduleName(entity.getModuleName())
                .actionType(entity.getActionType())
                .targetType(entity.getTargetType())
                .targetId(entity.getTargetId())
                .targetName(entity.getTargetName())
                .before(entity.getBeforeValue())
                .after(entity.getAfterValue())
                .summary(entity.getSummary())
                .operator(entity.getOperatorName() != null ? entity.getOperatorName() : entity.getOperatorEmail())
                .operatorEmail(entity.getOperatorEmail())
                .ip(entity.getIpAddress())
                .client(entity.getClientInfo())
                .requestMethod(entity.getRequestMethod())
                .requestPath(entity.getRequestPath())
                .result(entity.getResult())
                .memo(entity.getMemo())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
