package MoaMoa.example.HealthAssistant.dto.record;

import MoaMoa.example.HealthAssistant.entity.record.WearableMetric;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;

@Getter
@Builder
@Schema(description = "웨어러블 데이터 조회 응답 DTO")
public class WearableResponseDto {

    @Schema(description = "측정 일자", example = "2026-07-16")
    private LocalDate recordDate;

    @Schema(description = "활동 소모 칼로리", example = "500")
    private Integer activeCalories;

    @Schema(description = "걸음 수", example = "8500")
    private Integer stepCount;

    @Schema(description = "수면 시간(분 단위)", example = "420")
    private Integer sleepDurationMinutes;

    @Schema(description = "평균 심박수", example = "75")
    private Integer avgHeartRate;

    public static WearableResponseDto fromEntity(WearableMetric metric) {
        return WearableResponseDto.builder()
                .recordDate(metric.getRecordDate())
                .activeCalories(metric.getActiveCalories())
                .stepCount(metric.getStepCount())
                .sleepDurationMinutes(metric.getSleepDurationMinutes())
                .avgHeartRate(metric.getAvgHeartRate())
                .build();
    }
}
