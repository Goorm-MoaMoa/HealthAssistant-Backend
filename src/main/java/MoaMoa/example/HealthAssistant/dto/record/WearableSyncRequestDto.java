package MoaMoa.example.HealthAssistant.dto.record;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter @Setter
@NoArgsConstructor
@Schema(description = "웨어러블 데이터 동기화 요청 DTO")
public class WearableSyncRequestDto {

    @NotNull(message = "측정 일자는 필수입니다.")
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
}
