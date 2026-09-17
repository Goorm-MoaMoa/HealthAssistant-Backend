package MoaMoa.example.HealthAssistant.dto.analysis;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "코칭 메시지 응답 DTO")
public class CoachingMessageDto {

    @Schema(description = "코칭 메시지 ID")
    private UUID coachingMessageId;

    @Schema(description = "카테고리", example = "SLEEP")
    private String category;

    @Schema(description = "코칭 메시지 내용", example = "오늘은 수면 시간이 부족했어요. 일찍 취침하여 7시간 이상 수면을 취해보세요!")
    private String message;

    @Schema(description = "관련 분석 결과 ID")
    private Long analysisResultId;

    @Schema(description = "피로도 점수 (관련 분석 결과)")
    private Integer fatigueScore;

    @Schema(description = "유저 이메일")
    private String userEmail;

    @Schema(description = "유저 닉네임")
    private String userNickname;

    @Schema(description = "생성 일시")
    private LocalDateTime createdAt;
}
