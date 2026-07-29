package MoaMoa.example.HealthAssistant.dto.board;

import MoaMoa.example.HealthAssistant.entity.board.Inquiry;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Getter
@Builder
@Schema(description = "문의 게시글 응답 DTO")
public class InquiryResponseDto {

    private Long inquiryId;
    private String title;
    private String content;
    private String status; // PENDING, ANSWERED
    private String authorName;
    private LocalDateTime createdAt;
    private String memo;
    private List<InquiryCommentResponseDto> comments;

    public static InquiryResponseDto fromEntity(Inquiry inquiry) {
        return InquiryResponseDto.builder()
                .inquiryId(inquiry.getInquiryId())
                .title(inquiry.getTitle())
                .content(inquiry.getContent())
                .status(inquiry.getStatus())
                .authorName(inquiry.getAuthor().getNickname())
                .createdAt(inquiry.getCreatedAt())
                .memo(inquiry.getMemo())
                .comments(inquiry.getComments().stream()
                        .map(InquiryCommentResponseDto::fromEntity)
                        .collect(Collectors.toList()))
                .build();
    }
}
