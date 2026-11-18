package MoaMoa.example.HealthAssistant.controller.push;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.push.FcmTokenRequestDto;
import MoaMoa.example.HealthAssistant.dto.push.PushRequestDto;
import MoaMoa.example.HealthAssistant.dto.push.PushResponseDto;
import MoaMoa.example.HealthAssistant.service.push.PushService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/**
 * 푸시 알림 관리 API Controller
 *
 * 관리자 기능:
 *   POST /api/admin/push       → 푸시 알림 발송
 *   GET  /api/admin/push       → 발송 이력 조회
 *
 * 모바일 앱 기능:
 *   POST /api/push/token       → FCM 디바이스 토큰 등록/갱신
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class PushController {

    private final PushService pushService;

    // ────────────────────────────────────────────
    // 관리자 API (Admin Web — AdminPush.tsx)
    // ────────────────────────────────────────────

    /**
     * 푸시 알림 발송
     * POST /api/admin/push
     */
    @PostMapping("/api/admin/push")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponseDto<PushResponseDto>> sendPush(
            @RequestBody PushRequestDto request,
            @AuthenticationPrincipal Jwt jwt) {

        String adminEmail = jwt.getClaim("email");
        PushResponseDto result = pushService.sendPushNotification(request, adminEmail);
        return ResponseEntity.ok(ApiResponseDto.success("푸시 알림 발송 완료", result));
    }

    /**
     * 발송 이력 조회
     * GET /api/admin/push?page=0&size=20
     */
    @GetMapping("/api/admin/push")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponseDto<Page<PushResponseDto>>> getPushHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Page<PushResponseDto> history = pushService.getPushHistory(page, size);
        return ResponseEntity.ok(ApiResponseDto.success("발송 이력 조회 성공", history));
    }

    // ────────────────────────────────────────────
    // 모바일 앱 API (사용자 토큰 등록)
    // ────────────────────────────────────────────

    /**
     * FCM 디바이스 토큰 등록/갱신
     * POST /api/push/token
     *
     * 모바일 앱이 시작될 때 호출하여 FCM 토큰을 서버에 저장합니다.
     */
    @PostMapping("/api/push/token")
    public ResponseEntity<ApiResponseDto<String>> registerFcmToken(
            @RequestBody FcmTokenRequestDto request,
            @AuthenticationPrincipal Jwt jwt) {

        String userEmail = jwt.getClaim("email");
        pushService.registerFcmToken(userEmail, request);
        return ResponseEntity.ok(ApiResponseDto.success("FCM 토큰 등록 완료", "success"));
    }
}
