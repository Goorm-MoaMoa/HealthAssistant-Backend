package MoaMoa.example.HealthAssistant.dto.record;

import MoaMoa.example.HealthAssistant.entity.record.InbodyRecord;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;

@Getter
@Builder
@Schema(description = "인바디 데이터 조회 응답 DTO")
public class InbodyRecordResponseDto {

    @Schema(description = "측정 일자", example = "2026-07-16")
    private LocalDate measuredDate;

    @Schema(description = "체중(kg)", example = "70.5")
    private Double weight;

    @Schema(description = "골격근량(kg)", example = "33.2")
    private Double skeletalMuscleMass;

    @Schema(description = "체지방률(%)", example = "15.5")
    private Double bodyFatPercentage;

    @Schema(description = "기초대사량(kcal)", example = "1650")
    private Integer basalMetabolicRate;

    @Schema(description = "BMI", example = "23.0")
    private Double bmi;

    public static InbodyRecordResponseDto fromEntity(InbodyRecord record) {
        return InbodyRecordResponseDto.builder()
                .measuredDate(record.getMeasuredDate())
                .weight(record.getWeight())
                .skeletalMuscleMass(record.getSkeletalMuscleMass())
                .bodyFatPercentage(record.getBodyFatPercentage())
                .basalMetabolicRate(record.getBasalMetabolicRate())
                .bmi(record.getBmi())
                .build();
    }
}
