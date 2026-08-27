package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.annotation.AdminAuditLog;
import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.admin.AdminCoachingCreateRequestDto;
import MoaMoa.example.HealthAssistant.dto.analysis.CoachingMessageDto;
import MoaMoa.example.HealthAssistant.service.analysis.CoachingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/coaching")
@RequiredArgsConstructor
@Tag(name = "Admin Coaching", description = "관리자 전용 코칭 관리 API")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN', 'MONITORING_ADMIN')")
public class AdminCoachingController {

    private final CoachingService coachingService;

    @GetMapping("/messages")
    @Operation(summary = "전체 코칭 메시지 이력 조회", description = "회원들에게 발송된 모든 코칭 메시지 목록을 페이징 조회합니다.")
    public ResponseEntity<ApiResponseDto<Page<CoachingMessageDto>>> getAllCoachingMessages(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<CoachingMessageDto> result = coachingService.getAllCoachingMessages(pageable);
        return ResponseEntity.ok(ApiResponseDto.success("코칭 메시지 목록 조회 성공", result));
    }

    @PostMapping("/messages")
    @AdminAuditLog(actionType = "CREATE", moduleCode = "A-08", moduleName = "코칭 관리", summary = "수동 코칭 메시지 발송")
    @Operation(summary = "관리자 수동 코칭 메시지 발송", description = "특정 회원에게 관리자가 직접 맞춤형 코칭 메시지를 작성하여 전송하고 푸시 알림을 발송합니다.")
    public ResponseEntity<ApiResponseDto<CoachingMessageDto>> sendManualCoaching(
            @RequestBody AdminCoachingCreateRequestDto req,
            @AuthenticationPrincipal Jwt jwt) {
        String adminEmail = jwt.getClaimAsString("email");
        CoachingMessageDto result = coachingService.createManualCoachingMessage(
                req.getUserEmail(), req.getCategory(), req.getMessage(), adminEmail);
        return ResponseEntity.ok(ApiResponseDto.success("수동 코칭 메시지가 성공적으로 발송되었습니다.", result));
    }

    @GetMapping("/stats")
    @Operation(summary = "코칭 통계 조회", description = "코칭 메시지 발송 통계를 조회합니다.")
    public ResponseEntity<ApiResponseDto<Map<String, Object>>> getCoachingStats() {
        Map<String, Object> stats = coachingService.getCoachingStatistics();
        return ResponseEntity.ok(ApiResponseDto.success("코칭 통계 조회 성공", stats));
    }
}
