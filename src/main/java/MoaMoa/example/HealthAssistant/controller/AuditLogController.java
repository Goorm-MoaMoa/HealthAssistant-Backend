package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.admin.AuditLogCreateRequestDto;
import MoaMoa.example.HealthAssistant.dto.admin.AuditLogDto;
import MoaMoa.example.HealthAssistant.service.admin.AuditLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/audit-logs")
@RequiredArgsConstructor
@Tag(name = "Audit Log", description = "관리자 CRUD+X 통합 감사 로그 API")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN', 'MONITORING_ADMIN')")
public class AuditLogController {

    private final AuditLogService auditLogService;

    @GetMapping
    @Operation(summary = "감사 로그 페이징/검색 조회", description = "조건별 감사 로그를 페이징하여 조회합니다.")
    public ResponseEntity<ApiResponseDto<Page<AuditLogDto>>> getAuditLogs(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String moduleCode,
            @RequestParam(required = false) String actionType,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String operator,
            @RequestParam(required = false) String keyword,
            Pageable pageable) {

        Page<AuditLogDto> logs = auditLogService.searchLogs(
                startDate, endDate, moduleCode, actionType, result, operator, keyword, pageable
        );
        return ResponseEntity.ok(ApiResponseDto.success("감사 로그 조회 성공", logs));
    }

    @PostMapping
    @Operation(summary = "감사 로그 직접 기록 (메뉴 접근 READ 포함)", description = "프론트엔드 또는 외부 시스템에서 발생한 감사 로그를 기록합니다.")
    public ResponseEntity<ApiResponseDto<AuditLogDto>> createAuditLog(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AuditLogCreateRequestDto dto,
            HttpServletRequest request) {

        String adminEmail = jwt != null ? jwt.getClaimAsString("email") : dto.getOperatorEmail();
        String ip = extractClientIp(request);
        String userAgent = request.getHeader("User-Agent");

        AuditLogDto created = auditLogService.recordLog(adminEmail, dto, ip, userAgent);
        return ResponseEntity.ok(ApiResponseDto.success("감사 로그 기록 성공", created));
    }

    private String extractClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.split(",")[0].trim();
        }
        ip = request.getHeader("CloudFront-Viewer-Address");
        if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.split(":")[0].trim();
        }
        ip = request.getHeader("Proxy-Client-IP");
        if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
            return ip;
        }
        ip = request.getHeader("WL-Proxy-Client-IP");
        if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
            return ip;
        }
        ip = request.getHeader("HTTP_CLIENT_IP");
        if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
            return ip;
        }
        ip = request.getHeader("HTTP_X_FORWARDED_FOR");
        if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
