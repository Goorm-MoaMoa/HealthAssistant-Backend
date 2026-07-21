package MoaMoa.example.HealthAssistant.dto.analysis;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "분석 결과 이력 응답 DTO")
public class AnalysisHistoryDto {

    @Schema(description = "분석 결과 ID")
    private Long analysisResultId;

    @Schema(description = "분석 대상 일자")
    private LocalDate targetDate;

    @Schema(description = "분석 실행 일자")
    private LocalDate analysisDate;

    @Schema(description = "피로도 점수", example = "80")
    private Integer fatigueScore;

    @Schema(description = "피로도 레벨", example = "HIGH")
    private String fatigueLevel;

    @Schema(description = "수면 상태", example = "POOR")
    private String sleepStatus;

    @Schema(description = "활동 상태", example = "GOOD")
    private String activityStatus;

    @Schema(description = "심박수 상태", example = "NORMAL")
    private String heartRateStatus;

    @Schema(description = "신체 상태", example = "FAIR")
    private String bodyStatus;

    @Schema(description = "주요 원인", example = "수면 부족, 강도 높은 활동")
    private String mainFactors;

    @Schema(description = "분석 요약")
    private String analysisSummary;

    @Schema(description = "추천 행동 요약")
    private String recommendationSummary;

    @Schema(description = "생성 일시")
    private LocalDateTime createdAt;
}
