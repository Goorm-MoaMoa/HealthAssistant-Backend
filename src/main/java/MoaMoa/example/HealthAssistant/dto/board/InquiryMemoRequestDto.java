package MoaMoa.example.HealthAssistant.dto.board;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter @Setter
@NoArgsConstructor
@Schema(description = "문의 게시글 내부 메모 수정 요청 DTO")
public class InquiryMemoRequestDto {

    @Schema(description = "내부 메모 내용")
    private String memo;
}
