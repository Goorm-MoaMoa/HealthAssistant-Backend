package MoaMoa.example.HealthAssistant.service.push;

import MoaMoa.example.HealthAssistant.dto.push.FcmTokenRequestDto;
import MoaMoa.example.HealthAssistant.dto.push.PushRequestDto;
import MoaMoa.example.HealthAssistant.dto.push.PushResponseDto;
import MoaMoa.example.HealthAssistant.entity.push.PushNotification;
import MoaMoa.example.HealthAssistant.entity.push.UserFcmToken;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.PushNotificationRepository;
import MoaMoa.example.HealthAssistant.repository.UserFcmTokenRepository;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 푸시 알림 서비스
 *
 * 관리자가 작성한 푸시 알림을 Firebase Cloud Messaging(FCM)을 통해
 * 모바일 앱 사용자에게 발송합니다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PushService {

    private final PushNotificationRepository pushNotificationRepository;
    private final UserFcmTokenRepository userFcmTokenRepository;
    private final UserRepository userRepository;

    // ────────────────────────────────────────────
    // 관리자 API: 푸시 알림 발송
    // ────────────────────────────────────────────

    /**
     * 푸시 알림 생성 및 발송
     */
    @Transactional
    public PushResponseDto sendPushNotification(PushRequestDto request, String adminEmail) {
        // 1. 푸시 알림 DB 기록 생성
        PushNotification push = PushNotification.builder()
                .title(request.getTitle())
                .body(request.getBody())
                .targetType(request.getTargetType())
                .targetValue(request.getTargetValue())
                .scheduledAt(request.getScheduledAt())
                .createdBy(adminEmail)
                .build();

        pushNotificationRepository.save(push);

        // 2. 예약 발송이면 DB에만 저장하고 반환 (스케줄러가 처리)
        if (request.getScheduledAt() != null && request.getScheduledAt().isAfter(LocalDateTime.now())) {
            log.info("푸시 알림 예약 완료: {} → {}", request.getTitle(), request.getScheduledAt());
            return toDto(push);
        }

        // 3. 즉시 발송
        sendFcm(push);
        return toDto(push);
    }

    /**
     * FCM 실제 발송 로직
     */
    private void sendFcm(PushNotification push) {
        // Firebase가 초기화되지 않았으면 스킵
        if (FirebaseApp.getApps().isEmpty()) {
            log.warn("⚠️ Firebase 미초기화 — 푸시 발송 스킵 (DB에만 기록됨)");
            push.setStatus("FAILED");
            push.setFailedCount(0);
            pushNotificationRepository.save(push);
            return;
        }

        // 대상 FCM 토큰 목록 조회
        List<String> tokens = getTargetTokens(push.getTargetType(), push.getTargetValue());

        if (tokens.isEmpty()) {
            log.warn("발송 대상 FCM 토큰이 없습니다. targetType={}, targetValue={}",
                    push.getTargetType(), push.getTargetValue());
            push.setStatus("FAILED");
            push.setFailedCount(0);
            push.setSentCount(0);
            pushNotificationRepository.save(push);
            return;
        }

        // FCM 멀티캐스트 메시지 생성
        MulticastMessage message = MulticastMessage.builder()
                .setNotification(Notification.builder()
                        .setTitle(push.getTitle())
                        .setBody(push.getBody())
                        .build())
                .addAllTokens(tokens)
                .build();

        try {
            BatchResponse response = FirebaseMessaging.getInstance().sendEachForMulticast(message);

            push.setSentCount(response.getSuccessCount());
            push.setFailedCount(response.getFailureCount());
            push.setStatus(response.getFailureCount() == 0 ? "SENT" : "SENT");
            push.setSentAt(LocalDateTime.now());

            log.info("푸시 발송 완료: '{}' → 성공 {}, 실패 {}",
                    push.getTitle(), response.getSuccessCount(), response.getFailureCount());

            // 실패한 토큰 비활성화 처리
            deactivateFailedTokens(tokens, response);

        } catch (FirebaseMessagingException e) {
            log.error("FCM 발송 실패: {}", e.getMessage());
            push.setStatus("FAILED");
        }

        pushNotificationRepository.save(push);
    }

    /**
     * 대상 유형에 따른 FCM 토큰 목록 조회
     */
    private List<String> getTargetTokens(String targetType, String targetValue) {
        List<UserFcmToken> fcmTokens;

        switch (targetType) {
            case "ALL" -> fcmTokens = userFcmTokenRepository.findByIsActiveTrue();
            case "USER" -> {
                User user = userRepository.findByEmail(targetValue).orElse(null);
                if (user == null) return List.of();
                fcmTokens = userFcmTokenRepository.findByUserAndIsActiveTrue(user);
            }
            default -> fcmTokens = userFcmTokenRepository.findByIsActiveTrue();
        }

        return fcmTokens.stream()
                .map(UserFcmToken::getFcmToken)
                .toList();
    }

    /**
     * 발송 실패한 토큰을 비활성화 (유효하지 않은 디바이스 토큰 정리)
     */
    private void deactivateFailedTokens(List<String> tokens, BatchResponse response) {
        List<SendResponse> responses = response.getResponses();
        for (int i = 0; i < responses.size(); i++) {
            if (!responses.get(i).isSuccessful()) {
                String failedToken = tokens.get(i);
                userFcmTokenRepository.findByFcmToken(failedToken).ifPresent(token -> {
                    token.setIsActive(false);
                    userFcmTokenRepository.save(token);
                    log.info("비활성 FCM 토큰 처리: {}", failedToken.substring(0, 20) + "...");
                });
            }
        }
    }

    // ────────────────────────────────────────────
    // 관리자 API: 발송 이력 조회
    // ────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Page<PushResponseDto> getPushHistory(int page, int size) {
        return pushNotificationRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, size))
                .map(this::toDto);
    }

    // ────────────────────────────────────────────
    // 모바일 앱: FCM 토큰 등록/갱신
    // ────────────────────────────────────────────

    /**
     * 모바일 앱에서 FCM 토큰 등록 또는 갱신
     */
    @Transactional
    public void registerFcmToken(String userEmail, FcmTokenRequestDto request) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + userEmail));

        // 이미 등록된 토큰인지 확인
        userFcmTokenRepository.findByFcmToken(request.getFcmToken()).ifPresentOrElse(
                existingToken -> {
                    // 기존 토큰이 다른 유저 것이면 소유자 변경 (디바이스 양도 등)
                    existingToken.setUser(user);
                    existingToken.setDeviceType(request.getDeviceType());
                    existingToken.setIsActive(true);
                    userFcmTokenRepository.save(existingToken);
                    log.info("FCM 토큰 갱신: {} → {}", userEmail, request.getDeviceType());
                },
                () -> {
                    // 신규 토큰 등록
                    UserFcmToken newToken = UserFcmToken.builder()
                            .user(user)
                            .fcmToken(request.getFcmToken())
                            .deviceType(request.getDeviceType())
                            .isActive(true)
                            .build();
                    userFcmTokenRepository.save(newToken);
                    log.info("FCM 토큰 신규 등록: {} → {}", userEmail, request.getDeviceType());
                }
        );
    }

    // ── DTO 변환 ──

    private PushResponseDto toDto(PushNotification p) {
        return PushResponseDto.builder()
                .pushId(p.getPushId())
                .title(p.getTitle())
                .body(p.getBody())
                .targetType(p.getTargetType())
                .targetValue(p.getTargetValue())
                .status(p.getStatus())
                .sentCount(p.getSentCount())
                .failedCount(p.getFailedCount())
                .scheduledAt(p.getScheduledAt())
                .sentAt(p.getSentAt())
                .createdBy(p.getCreatedBy())
                .createdAt(p.getCreatedAt())
                .build();
    }
}
