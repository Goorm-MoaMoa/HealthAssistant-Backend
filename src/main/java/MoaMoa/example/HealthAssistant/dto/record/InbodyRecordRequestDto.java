package MoaMoa.example.HealthAssistant.dto.record;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter @Setter
@NoArgsConstructor
@Schema(description = "인바디 데이터 등록 요청 DTO")
public class InbodyRecordRequestDto {

    @NotNull(message = "측정 일자는 필수입니다.")
    @Schema(description = "측정 일자", example = "2026-07-16")
    private LocalDate measuredDate;

    @NotNull(message = "체중은 필수입니다.")
    @Schema(description = "체중(kg)", example = "70.5")
    private Double weight;

    @NotNull(message = "골격근량은 필수입니다.")
    @Schema(description = "골격근량(kg)", example = "33.2")
    private Double skeletalMuscleMass;

    @NotNull(message = "체지방률은 필수입니다.")
    @Schema(description = "체지방률(%)", example = "15.5")
    private Double bodyFatPercentage;

    @Schema(description = "기초대사량(kcal)", example = "1650")
    private Integer basalMetabolicRate;

    @Schema(description = "BMI", example = "23.0")
    private Double bmi;

    @Schema(description = "메모")
    private String memo;

    @Schema(description = "기존 데이터 덮어쓰기 여부 (true: 덮어쓰기, false: 중복 시 에러 발생)", defaultValue = "false")
    private boolean forceUpdate = false;
}
