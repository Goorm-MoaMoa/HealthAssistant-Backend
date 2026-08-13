package MoaMoa.example.HealthAssistant.dto.board;

import MoaMoa.example.HealthAssistant.entity.board.InquiryComment;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
@Schema(description = "문의 댓글(답변) 응답 DTO")
public class InquiryCommentResponseDto {

    private Long commentId;
    private String content;
    private String adminName;
    private LocalDateTime createdAt;

    public static InquiryCommentResponseDto fromEntity(InquiryComment comment) {
        return InquiryCommentResponseDto.builder()
                .commentId(comment.getCommentId())
                .content(comment.getContent())
                .adminName(comment.getAdmin().getNickname())
                .createdAt(comment.getCreatedAt())
                .build();
    }
}
