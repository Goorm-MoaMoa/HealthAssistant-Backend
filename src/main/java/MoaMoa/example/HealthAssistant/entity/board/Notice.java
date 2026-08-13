package MoaMoa.example.HealthAssistant.entity.board;

import MoaMoa.example.HealthAssistant.entity.common.BaseTimeEntity;
import MoaMoa.example.HealthAssistant.entity.user.User;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "notices")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notice extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notice_id")
    private Long noticeId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String content;

    // 공지사항 작성자 (관리자)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User author;
}
