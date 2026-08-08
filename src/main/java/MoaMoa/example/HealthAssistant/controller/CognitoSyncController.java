package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/public/cognito-sync")
@RequiredArgsConstructor
@Tag(name = "CognitoSync", description = "AWS Cognito 이벤트 동기화 수신 전용 API")
public class CognitoSyncController {

    private final UserRepository userRepository;

    @Data
    public static class CognitoSyncRequest {
        private String username;
        private String eventName;
    }

    @PostMapping
    @org.springframework.transaction.annotation.Transactional
    @Operation(summary = "Cognito 유저 삭제/비활성화 이벤트 동기화", description = "EventBridge/Lambda에서 전송한 유저 삭제 및 비활성화 이벤트를 수신하여 DB 상태를 INACTIVE로 변경합니다.")
    public ResponseEntity<ApiResponseDto<String>> syncCognitoEvent(@RequestBody CognitoSyncRequest req) {
        log.info(">>> Cognito Sync Event Received: username={}, eventName={}", req.getUsername(), req.getEventName());

        if (req.getUsername() == null || req.getUsername().isBlank()) {
            return ResponseEntity.badRequest().body(ApiResponseDto.error(400, "username이 누락되었습니다."));
        }

        String target = req.getUsername().trim();

        // 1. 이메일 기반 업데이트 시도
        int affected = userRepository.updateStatusByEmail(target, "INACTIVE");

        // 2. 이메일로 영향받은 행이 없으면 UUID로 업데이트 시도
        if (affected == 0) {
            try {
                UUID uuid = UUID.fromString(target);
                affected = userRepository.updateStatusByUserId(uuid, "INACTIVE");
            } catch (Exception ignored) {
            }
        }

        if (affected > 0) {
            log.info(">>> Cognito Sync SUCCESS: target {} status updated to INACTIVE", target);
            return ResponseEntity.ok(ApiResponseDto.success("유저 상태가 성공적으로 INACTIVE로 변경되었습니다.", target));
        } else {
            log.warn(">>> Cognito Sync WARN: User not found for target {}", target);
            return ResponseEntity.ok(ApiResponseDto.success("해당 유저를 DB에서 찾을 수 없어 건너뛰었습니다.", target));
        }
    }
}
