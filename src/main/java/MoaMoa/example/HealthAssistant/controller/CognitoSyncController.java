package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.service.UserAccountDeletionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

@Slf4j
@RestController
@RequestMapping("/api/public/cognito-sync")
@RequiredArgsConstructor
@Tag(name = "CognitoSync", description = "AWS Cognito 이벤트 동기화 수신 전용 API")
public class CognitoSyncController {

    private static final int MIN_SECRET_LENGTH = 32;
    private static final Set<String> DELETE_EVENTS = Set.of("admindeleteuser", "deleteuser");
    private static final Set<String> DISABLE_EVENTS = Set.of("admindisableuser", "disableuser");
    private static final Set<String> ENABLE_EVENTS = Set.of("adminenableuser", "enableuser");

    private final UserAccountDeletionService userAccountDeletionService;

    @Value("${cognito.sync.secret:}")
    private String cognitoSyncSecret;

    @Data
    public static class CognitoSyncRequest {
        private String username;
        private String eventName;
    }

    @PostMapping
    @Operation(
            summary = "Cognito 유저 삭제/비활성화 이벤트 동기화",
            description = "EventBridge/Lambda에서 전송한 유저 삭제 이벤트(AdminDeleteUser, DeleteUser)는 DB에서 영구 삭제하고, 비활성화 이벤트(AdminDisableUser, DisableUser)는 상태를 INACTIVE로 변경합니다."
    )
    public ResponseEntity<ApiResponseDto<String>> syncCognitoEvent(
            @RequestHeader(value = "X-Cognito-Sync-Secret", required = false) String suppliedSecret,
            @RequestBody CognitoSyncRequest req) {

        if (!isValidSecret(suppliedSecret)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponseDto.error(401, "유효하지 않은 Cognito Sync 시크릿입니다."));
        }

        log.info(">>> Cognito Sync Event Received: username={}, eventName={}", req.getUsername(), req.getEventName());

        if (req.getUsername() == null || req.getUsername().isBlank()) {
            return ResponseEntity.badRequest().body(ApiResponseDto.error(400, "username이 누락되었습니다."));
        }
        if (req.getEventName() == null || req.getEventName().isBlank()) {
            return ResponseEntity.badRequest().body(ApiResponseDto.error(400, "eventName이 누락되었습니다."));
        }

        String target = req.getUsername().trim();
        String normalizedEvent = req.getEventName().trim().toLowerCase(Locale.ROOT);

        if (DELETE_EVENTS.contains(normalizedEvent)) {
            Optional<UserAccountDeletionService.DeletionResult> result =
                    userAccountDeletionService.deleteByIdentifierIfPresent(target);
            if (result.isPresent()) {
                return ResponseEntity.ok(ApiResponseDto.success("Cognito 삭제 이벤트에 따라 유저가 DB에서 삭제되었습니다.", target));
            }
            log.warn(">>> Cognito Sync WARN (DELETE): User not found for target {}", target);
            return ResponseEntity.ok(ApiResponseDto.success("해당 유저를 DB에서 찾을 수 없어 건너뛰었습니다.", target));
        }

        if (DISABLE_EVENTS.contains(normalizedEvent)) {
            boolean updated = userAccountDeletionService.deactivateByIdentifierIfPresent(target);
            if (updated) {
                return ResponseEntity.ok(ApiResponseDto.success("유저 상태가 성공적으로 INACTIVE로 변경되었습니다.", target));
            }
            log.warn(">>> Cognito Sync WARN (DISABLE): User not found for target {}", target);
            return ResponseEntity.ok(ApiResponseDto.success("해당 유저를 DB에서 찾을 수 없어 건너뛰었습니다.", target));
        }

        if (ENABLE_EVENTS.contains(normalizedEvent)) {
            boolean updated = userAccountDeletionService.activateByIdentifierIfPresent(target);
            if (updated) {
                return ResponseEntity.ok(ApiResponseDto.success("유저 상태가 성공적으로 ACTIVE로 변경되었습니다.", target));
            }
            log.warn(">>> Cognito Sync WARN (ENABLE): User not found for target {}", target);
            return ResponseEntity.ok(ApiResponseDto.success("해당 유저를 DB에서 찾을 수 없어 건너뛰었습니다.", target));
        }

        return ResponseEntity.badRequest()
                .body(ApiResponseDto.error(400, "지원하지 않는 Cognito 이벤트입니다: " + req.getEventName().trim()));
    }

    private boolean isValidSecret(String suppliedSecret) {
        if (cognitoSyncSecret == null || cognitoSyncSecret.isBlank() || cognitoSyncSecret.length() < MIN_SECRET_LENGTH) {
            log.error("[COGNITO_SYNC] cognito.sync.secret 미설정 또는 길이 부족(최소 {}자)으로 요청을 거부했습니다.", MIN_SECRET_LENGTH);
            return false;
        }
        if (suppliedSecret == null) {
            return false;
        }
        return MessageDigest.isEqual(
                cognitoSyncSecret.getBytes(StandardCharsets.UTF_8),
                suppliedSecret.getBytes(StandardCharsets.UTF_8));
    }
}
