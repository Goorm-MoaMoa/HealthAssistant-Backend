package MoaMoa.example.HealthAssistant.dto.board;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter @Setter
@NoArgsConstructor
@Schema(description = "공지사항 등록/수정 요청 DTO")
public class NoticeRequestDto {

    @NotBlank(message = "제목은 필수입니다.")
    @Schema(description = "공지사항 제목")
    private String title;

    @NotBlank(message = "내용은 필수입니다.")
    @Schema(description = "공지사항 내용")
    private String content;
}
