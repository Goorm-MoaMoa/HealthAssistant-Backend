package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.admin.ErrorLogDto;
import MoaMoa.example.HealthAssistant.service.admin.ErrorLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 에러 로그 관리 API Controller
 * 어드민 웹(AdminErrors.tsx)과 통신하여 에러/실패 로그를 관리합니다.
 *
 * 접근 권한: SUPER_ADMIN, MONITORING_ADMIN
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/errors")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'MONITORING_ADMIN')")
public class ErrorLogController {

    private final ErrorLogService errorLogService;

    /**
     * 에러 목록 조회 (필터링 + 페이징)
     * GET /api/admin/errors?severity=HIGH&status=NEW&page=0&size=20
     */
    @GetMapping
    public ResponseEntity<ApiResponseDto<Page<ErrorLogDto>>> getErrorLogs(
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Page<ErrorLogDto> errorLogs = errorLogService.getErrorLogs(severity, status, page, size);
        return ResponseEntity.ok(ApiResponseDto.success("에러 로그 목록 조회 성공", errorLogs));
    }

    /**
     * 에러 상세 조회 (스택 트레이스 포함)
     * GET /api/admin/errors/{errorId}
     */
    @GetMapping("/{errorId}")
    public ResponseEntity<ApiResponseDto<ErrorLogDto>> getErrorLogDetail(@PathVariable Long errorId) {
        ErrorLogDto errorLog = errorLogService.getErrorLogDetail(errorId);
        return ResponseEntity.ok(ApiResponseDto.success("에러 상세 조회 성공", errorLog));
    }

    /**
     * 에러 상태 변경
     * PUT /api/admin/errors/{errorId}/status
     * Body: { "status": "INVESTIGATING" }
     */
    @PutMapping("/{errorId}/status")
    public ResponseEntity<ApiResponseDto<ErrorLogDto>> updateStatus(
            @PathVariable Long errorId,
            @RequestBody Map<String, String> body) {

        String newStatus = body.get("status");
        ErrorLogDto updated = errorLogService.updateStatus(errorId, newStatus);
        return ResponseEntity.ok(ApiResponseDto.success("에러 상태 변경 완료", updated));
    }

    /**
     * 담당자 배정
     * PUT /api/admin/errors/{errorId}/assign
     * Body: { "assignedTo": "admin@example.com" }
     */
    @PutMapping("/{errorId}/assign")
    public ResponseEntity<ApiResponseDto<ErrorLogDto>> assignTo(
            @PathVariable Long errorId,
            @RequestBody Map<String, String> body) {

        String assignee = body.get("assignedTo");
        ErrorLogDto updated = errorLogService.assignTo(errorId, assignee);
        return ResponseEntity.ok(ApiResponseDto.success("담당자 배정 완료", updated));
    }

    /**
     * 메모 업데이트
     * PUT /api/admin/errors/{errorId}/memo
     * Body: { "memo": "원인 파악 중..." }
     */
    @PutMapping("/{errorId}/memo")
    public ResponseEntity<ApiResponseDto<ErrorLogDto>> updateMemo(
            @PathVariable Long errorId,
            @RequestBody Map<String, String> body) {

        String memo = body.get("memo");
        ErrorLogDto updated = errorLogService.updateMemo(errorId, memo);
        return ResponseEntity.ok(ApiResponseDto.success("메모 업데이트 완료", updated));
    }

    /**
     * 에러 통계 조회 (최근 7일)
     * GET /api/admin/errors/stats
     */
    @GetMapping("/stats")
    public ResponseEntity<ApiResponseDto<Map<String, Object>>> getErrorStats() {
        Map<String, Object> stats = errorLogService.getErrorStats();
        return ResponseEntity.ok(ApiResponseDto.success("에러 통계 조회 성공", stats));
    }
}
