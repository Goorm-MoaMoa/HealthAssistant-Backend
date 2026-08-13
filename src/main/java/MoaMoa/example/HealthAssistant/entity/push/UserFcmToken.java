package MoaMoa.example.HealthAssistant.entity.push;

import MoaMoa.example.HealthAssistant.entity.user.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 사용자 FCM 토큰 Entity
 * 모바일 앱에서 푸시 알림을 수신하기 위한 Firebase Cloud Messaging 디바이스 토큰을 저장합니다.
 */
@Entity
@Table(name = "user_fcm_tokens", indexes = {
        @Index(name = "idx_fcm_user", columnList = "user_id"),
        @Index(name = "idx_fcm_active", columnList = "is_active")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserFcmToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "token_id")
    private Long tokenId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "fcm_token", nullable = false, length = 500)
    private String fcmToken; // Firebase Cloud Messaging 디바이스 토큰

    @Column(name = "device_type", length = 20)
    private String deviceType; // ANDROID, IOS

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true; // 토큰 활성 여부

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
