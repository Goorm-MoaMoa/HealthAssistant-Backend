package MoaMoa.example.HealthAssistant.controller.analysis;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.analysis.CoachingMessageDto;
import MoaMoa.example.HealthAssistant.service.analysis.CoachingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/coaching")
@RequiredArgsConstructor
@Tag(name = "Coaching", description = "AI 코칭 메시지 API")
public class CoachingController {

    private final CoachingService coachingService;

    @GetMapping("/admin/messages")
    @Operation(summary = "전체 코칭 메시지 목록 조회 (관리자용)", description = "전체 사용자의 코칭 메시지를 최신순으로 페이징 조회합니다.")
    public ResponseEntity<ApiResponseDto<Page<CoachingMessageDto>>> getAllCoachingMessages(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        
        Page<CoachingMessageDto> messages = coachingService.getAllCoachingMessages(page, size);
        return ResponseEntity.ok(ApiResponseDto.success("전체 코칭 메시지 목록 조회 성공", messages));
    }

    @GetMapping("/messages")
    @Operation(summary = "코칭 메시지 목록 조회", description = "나의 과거 코칭 메시지 목록을 최신순으로 조회합니다.")
    public ResponseEntity<ApiResponseDto<List<CoachingMessageDto>>> getCoachingMessages(
            @AuthenticationPrincipal Jwt jwt) {
        
        String email = jwt.getClaimAsString("email");
        List<CoachingMessageDto> messages = coachingService.getCoachingMessages(email);
        
        return ResponseEntity.ok(ApiResponseDto.success("코칭 메시지 목록 조회 성공", messages));
    }

    @GetMapping("/messages/latest")
    @Operation(summary = "최근 코칭 메시지 1건 조회", description = "가장 최근에 발급된 코칭 메시지 1건을 조회합니다. (메인 화면용)")
    public ResponseEntity<ApiResponseDto<CoachingMessageDto>> getLatestCoachingMessage(
            @AuthenticationPrincipal Jwt jwt) {
        
        String email = jwt.getClaimAsString("email");
        CoachingMessageDto latest = coachingService.getLatestCoachingMessage(email);
        
        return ResponseEntity.ok(ApiResponseDto.success("최근 코칭 메시지 조회 성공", latest));
    }
}
