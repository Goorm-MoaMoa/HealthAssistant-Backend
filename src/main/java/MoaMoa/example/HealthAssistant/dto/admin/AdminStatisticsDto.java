package MoaMoa.example.HealthAssistant.dto.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "관리자용 시스템 통계 응답 DTO")
public class AdminStatisticsDto {
    private long totalUsers;
    private long activeUsers;
    private long totalAnalysisResults;
    private long todayAnalysisResults;
    private long totalCoachingMessages;
}
