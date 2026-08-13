package MoaMoa.example.HealthAssistant.dto.board;

import MoaMoa.example.HealthAssistant.entity.board.Notice;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
@Schema(description = "공지사항 응답 DTO")
public class NoticeResponseDto {

    private Long noticeId;
    private String title;
    private String content;
    private String authorName; // 작성자 이름/닉네임
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static NoticeResponseDto fromEntity(Notice notice) {
        return NoticeResponseDto.builder()
                .noticeId(notice.getNoticeId())
                .title(notice.getTitle())
                .content(notice.getContent())
                .authorName(notice.getAuthor().getNickname())
                .createdAt(notice.getCreatedAt())
                .updatedAt(notice.getUpdatedAt())
                .build();
    }
}
