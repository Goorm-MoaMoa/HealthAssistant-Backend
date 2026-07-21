package MoaMoa.example.HealthAssistant.controller.analysis;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisHistoryDto;
import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisResponseDto;
import MoaMoa.example.HealthAssistant.service.analysis.AnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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
        AnalysisResponseDto response = analysisService.analyzeHealthData(email);
        
        return ResponseEntity.ok(ApiResponseDto.success("분석이 완료되었습니다.", response));
    }

    @GetMapping("/history")
    @Operation(summary = "분석 결과 이력 조회", description = "나의 과거 분석 결과를 최신순으로 조회합니다.")
    public ResponseEntity<ApiResponseDto<List<AnalysisHistoryDto>>> getAnalysisHistory(
            @AuthenticationPrincipal Jwt jwt) {

        String email = jwt.getClaimAsString("email");
        List<AnalysisHistoryDto> history = analysisService.getAnalysisHistory(email);

        return ResponseEntity.ok(ApiResponseDto.success("분석 이력 조회 성공", history));
    }

    @GetMapping("/{id}")
    @Operation(summary = "분석 결과 상세 조회", description = "특정 분석 결과의 상세 내용을 조회합니다.")
    public ResponseEntity<ApiResponseDto<AnalysisHistoryDto>> getAnalysisDetail(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        String email = jwt.getClaimAsString("email");
        AnalysisHistoryDto detail = analysisService.getAnalysisDetail(email, id);

        return ResponseEntity.ok(ApiResponseDto.success("분석 결과 조회 성공", detail));
    }
}

