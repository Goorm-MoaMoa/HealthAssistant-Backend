package MoaMoa.example.HealthAssistant.service.admin;

import MoaMoa.example.HealthAssistant.dto.admin.AuditLogCreateRequestDto;
import MoaMoa.example.HealthAssistant.dto.admin.AuditLogDto;
import MoaMoa.example.HealthAssistant.entity.admin.AuditLog;
import MoaMoa.example.HealthAssistant.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    @Transactional
    public AuditLogDto recordLog(String adminEmail, AuditLogCreateRequestDto dto, String ipAddress, String userAgent) {
        AuditLog auditLog = AuditLog.builder()
                .moduleCode(dto.getModuleCode())
                .moduleName(dto.getModuleName())
                .actionType(dto.getActionType())
                .targetType(dto.getTargetType())
                .targetId(dto.getTargetId())
                .targetName(dto.getTargetName())
                .beforeValue(dto.getBefore())
                .afterValue(dto.getAfter())
                .summary(dto.getSummary())
                .operatorEmail(adminEmail != null ? adminEmail : (dto.getOperatorEmail() != null ? dto.getOperatorEmail() : "system@admin.com"))
                .operatorName(dto.getOperator() != null ? dto.getOperator() : adminEmail)
                .ipAddress(ipAddress != null ? ipAddress : "127.0.0.1")
                .clientInfo(userAgent != null ? userAgent : "Admin Web Client")
                .requestMethod(dto.getRequestMethod() != null ? dto.getRequestMethod() : "GET")
                .requestPath(dto.getRequestPath() != null ? dto.getRequestPath() : dto.getRelatedPath())
                .result("성공")
                .memo(dto.getMemo())
                .build();

        AuditLog saved = auditLogRepository.save(auditLog);
        log.info("Audit Log Created: [{}] {} - by {}", saved.getModuleCode(), saved.getActionType(), saved.getOperatorEmail());
        return AuditLogDto.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public Page<AuditLogDto> searchLogs(
            String startDateStr,
            String endDateStr,
            String moduleCode,
            String actionType,
            String result,
            String operatorEmail,
            String keyword,
            Pageable pageable) {

        LocalDateTime start = (startDateStr != null && !startDateStr.isBlank())
                ? LocalDate.parse(startDateStr).atStartOfDay()
                : LocalDateTime.of(2000, 1, 1, 0, 0, 0);

        LocalDateTime end = (endDateStr != null && !endDateStr.isBlank())
                ? LocalDate.parse(endDateStr).atTime(LocalTime.MAX)
                : LocalDateTime.of(2099, 12, 31, 23, 59, 59);

        String safeModuleCode = (moduleCode != null && !moduleCode.isBlank()) ? moduleCode : "";
        String safeActionType = (actionType != null && !actionType.isBlank()) ? actionType : "";
        String safeResult = (result != null && !result.isBlank()) ? result : "";
        String safeOperatorEmail = (operatorEmail != null && !operatorEmail.isBlank()) ? operatorEmail : "";
        String safeKeyword = (keyword != null && !keyword.isBlank()) ? keyword.trim() : "";

        return auditLogRepository.searchAuditLogs(
                start, end, safeModuleCode, safeActionType, safeResult, safeOperatorEmail, safeKeyword, pageable
        ).map(AuditLogDto::fromEntity);
    }
}