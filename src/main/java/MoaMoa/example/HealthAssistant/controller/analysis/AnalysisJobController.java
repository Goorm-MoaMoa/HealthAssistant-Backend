package MoaMoa.example.HealthAssistant.controller.analysis;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisJobResponse;
import MoaMoa.example.HealthAssistant.service.analysis.AnalysisJobService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/analysis/jobs")
@RequiredArgsConstructor
public class AnalysisJobController {
    private final AnalysisJobService service;

    @PostMapping
    public ResponseEntity<ApiResponseDto<AnalysisJobResponse>> request(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "Idempotency-Key", required = false) String requestKey) {
        var result = service.request(jwt == null ? null : jwt.getClaimAsString("email"), requestKey);
        return ResponseEntity.accepted().location(URI.create("/api/analysis/jobs/" + result.jobId()))
                .body(new ApiResponseDto<>(202, "분석 요청이 접수되었습니다.", result));
    }

    @GetMapping("/{jobId}")
    public ResponseEntity<ApiResponseDto<AnalysisJobResponse>> get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID jobId) {
        return ResponseEntity.ok(ApiResponseDto.success(service.get(jwt == null ? null : jwt.getClaimAsString("email"), jobId)));
    }
}
