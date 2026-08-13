package MoaMoa.example.HealthAssistant.dto.push;

import lombok.*;

/**
 * FCM 토큰 등록/갱신 DTO (모바일 앱 → 서버)
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FcmTokenRequestDto {

    private String fcmToken;    // Firebase Cloud Messaging 디바이스 토큰
    private String deviceType;  // ANDROID 또는 IOS
}
