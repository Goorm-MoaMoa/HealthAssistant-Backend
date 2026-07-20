package MoaMoa.example.HealthAssistant.controller.analysis;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisResponseDto;
import MoaMoa.example.HealthAssistant.service.analysis.AnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analysis")
@RequiredArgsConstructor
@Tag(name = "Analysis", description = "AI 건강 데이터 분석 API")
public class AnalysisController {

    private final AnalysisService analysisService;

    @PostMapping("/request")
    @Operation(summary = "건강 데이터 분석 요청", description = "오늘 측정된 건강 데이터를 바탕으로 AI 분석 서버에 분석을 요청합니다.")
    public ResponseEntity<ApiResponseDto<AnalysisResponseDto>> requestAnalysis(
            @AuthenticationPrincipal Jwt jwt) {
        
        String email = jwt.getClaimAsString("email");
        
        // 에러(400, 503 등)가 발생하면 GlobalExceptionHandler(향후 구현) 또는 기본 예외 응답으로 처리됨
        AnalysisResponseDto response = analysisService.analyzeHealthData(email);
        
        return ResponseEntity.ok(ApiResponseDto.success("분석이 완료되었습니다.", response));
    }
}
