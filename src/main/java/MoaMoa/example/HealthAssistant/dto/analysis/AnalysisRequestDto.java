package MoaMoa.example.HealthAssistant.dto.analysis;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;

@Getter
@Builder
public class AnalysisRequestDto {
    private String userEmail;
    private LocalDate targetDate;
    
    // 웨어러블 요약 정보
    private Integer activeCalories;
    private Integer sleepDurationMinutes;
    private Integer avgHeartRate;
    
    // 인바디 요약 정보 (최신 데이터)
    private Double weight;
    private Double bodyFatPercentage;
    private Double skeletalMuscleMass;
}
