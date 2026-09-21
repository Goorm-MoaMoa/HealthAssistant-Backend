package MoaMoa.example.HealthAssistant.service.analysis;

import MoaMoa.example.HealthAssistant.dto.analysis.CoachingMessageDto;
import MoaMoa.example.HealthAssistant.dto.push.PushRequestDto;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisResult;
import MoaMoa.example.HealthAssistant.entity.analysis.CoachingMessage;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.CoachingMessageRepository;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import MoaMoa.example.HealthAssistant.service.push.PushService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class CoachingService {

    private final CoachingMessageRepository coachingMessageRepository;
    private final UserRepository userRepository;
    private final PushService pushService;

    /**
     * AI 분석 결과를 기반으로 코칭 메시지 자동 생성 및 FCM 푸시 알림 전송
     */
    @Transactional
    public void createCoachingMessage(User user, AnalysisResult analysisResult) {
        String category = determineCategory(analysisResult);
        String message = generateCoachingMessage(analysisResult);

        CoachingMessage coachingMessage = CoachingMessage.builder()
                .user(user)
                .analysisResult(analysisResult)
                .category(category)
                .message(message)
                .build();

        coachingMessageRepository.save(coachingMessage);
        log.info("유저 {} 에게 코칭 메시지 생성 완료: [{}] {}", user.getEmail(), category, message);

        // 🔔 FCM 푸시 알림 자동 전송
        try {
            PushRequestDto pushReq = PushRequestDto.builder()
                    .title("💡 오늘의 맞춤 건강 코칭 도착")
                    .body(message)
                    .targetType("USER")
                    .targetValue(user.getEmail())
                    .build();
            pushService.sendPushNotification(pushReq, "SYSTEM");
        } catch (Exception e) {
            log.warn("코칭 메시지 푸시 알림 발송 중 경고(계속 진행): {}", e.getMessage());
        }
    }

    /**
     * 관리자가 특정 유저에게 직접 수동 코칭 메시지 발송
     */
    @Transactional
    public CoachingMessageDto createManualCoachingMessage(String userEmail, String category, String message, String adminEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new IllegalArgumentException("대상 사용자를 찾을 수 없습니다: " + userEmail));

        CoachingMessage coachingMessage = CoachingMessage.builder()
                .user(user)
                .category(category != null && !category.isBlank() ? category : "GENERAL")
                .message(message)
                .build();

        CoachingMessage saved = coachingMessageRepository.save(coachingMessage);
        log.info("관리자 {} 가 유저 {} 에게 수동 코칭 메시지 생성", adminEmail, userEmail);

        // 관리자 작성 맞춤 푸시 전송
        try {
            PushRequestDto pushReq = PushRequestDto.builder()
                    .title("🩺 건강 관리자 1:1 맞춤 코칭 도착")
                    .body(message)
                    .targetType("USER")
                    .targetValue(userEmail)
                    .build();
            pushService.sendPushNotification(pushReq, adminEmail);
        } catch (Exception e) {
            log.warn("수동 코칭 푸시 알림 발송 실패: {}", e.getMessage());
        }

        return toDto(saved);
    }

    /**
     * 전체 코칭 메시지 목록 페이징 조회 (관리자용)
     */
    @Transactional(readOnly = true)
    public Page<CoachingMessageDto> getAllCoachingMessages(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        return coachingMessageRepository.findAllByOrderByCreatedAtDesc(pageable)
                .map(this::toDto);
    }

    /**
     * 나의 코칭 메시지 목록 조회 (최신순)
     */
    @Transactional(readOnly = true)
    public List<CoachingMessageDto> getCoachingMessages(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        return coachingMessageRepository.findByUserOrderByCreatedAtDesc(user)
                .stream()
                .map(this::toDto)
                .toList();
    }

    /**
     * 가장 최근 코칭 메시지 1건 조회
     */
    @Transactional(readOnly = true)
    public CoachingMessageDto getLatestCoachingMessage(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        CoachingMessage latest = coachingMessageRepository.findTopByUserOrderByCreatedAtDesc(user)
                .orElseThrow(() -> new IllegalArgumentException("아직 코칭 메시지가 없습니다. 먼저 건강 데이터 분석을 요청해 주세요."));

        return toDto(latest);
    }

    /**
     * 관리자용: 전체 코칭 메시지 페이징 조회
     */
    @Transactional(readOnly = true)
    public Page<CoachingMessageDto> getAllCoachingMessages(Pageable pageable) {
        return coachingMessageRepository.findAll(pageable).map(this::toDto);
    }

    /**
     * 관리자용: 코칭 메시지 통계
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getCoachingStatistics() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalCount", coachingMessageRepository.count());
        return stats;
    }

    // ── 내부 헬퍼 메서드 ──

    private String determineCategory(AnalysisResult result) {
        if ("POOR".equals(result.getSleepStatus())) return "SLEEP";
        if ("POOR".equals(result.getActivityStatus())) return "ACTIVITY";
        if ("ABNORMAL".equals(result.getHeartRateStatus())) return "HEART_RATE";
        if ("POOR".equals(result.getBodyStatus())) return "BODY";
        if (result.getFatigueScore() != null && result.getFatigueScore() >= 70) return "FATIGUE";
        return "GENERAL";
    }

    private String generateCoachingMessage(AnalysisResult result) {
        StringBuilder sb = new StringBuilder();
        int score = result.getFatigueScore() != null ? result.getFatigueScore() : 0;

        if (score >= 80) {
            sb.append("⚠️ 오늘 피로도가 매우 높습니다(").append(score).append("점). ");
        } else if (score >= 60) {
            sb.append("😐 오늘 피로도가 다소 높은 편입니다(").append(score).append("점). ");
        } else if (score >= 40) {
            sb.append("🙂 오늘 컨디션이 보통입니다(").append(score).append("점). ");
        } else {
            sb.append("😊 오늘 컨디션이 좋습니다(").append(score).append("점)! ");
        }

        if ("POOR".equals(result.getSleepStatus())) {
            sb.append("수면 시간이 부족해요. 오늘은 일찍 취침하여 7시간 이상 수면을 취해보세요. ");
        }
        if ("POOR".equals(result.getActivityStatus())) {
            sb.append("활동량이 부족합니다. 가벼운 산책이나 스트레칭으로 몸을 움직여 보세요. ");
        }
        if ("GOOD".equals(result.getActivityStatus()) && score >= 70) {
            sb.append("활동량은 충분하지만 피로가 누적되어 있어요. 오늘은 무리한 운동보다 가벼운 회복 운동을 추천합니다. ");
        }

        if (result.getRecommendationSummary() != null && !result.getRecommendationSummary().isEmpty()) {
            sb.append(result.getRecommendationSummary());
        }

        return sb.toString().trim();
    }

    /** Store coaching atomically with worker completion. Push delivery is a separate concern. */
    @Transactional
    public void createWorkerCoachingMessage(User user, AnalysisResult result) {
        coachingMessageRepository.save(CoachingMessage.builder().user(user).analysisResult(result)
                .category(determineCategory(result)).message(generateCoachingMessage(result)).build());
    }

    private CoachingMessageDto toDto(CoachingMessage msg) {
        return CoachingMessageDto.builder()
                .coachingMessageId(msg.getCoachingMessageId())
                .category(msg.getCategory())
                .message(msg.getMessage())
                .analysisResultId(msg.getAnalysisResult() != null ? msg.getAnalysisResult().getAnalysisResultId() : null)
                .fatigueScore(msg.getAnalysisResult() != null ? msg.getAnalysisResult().getFatigueScore() : null)
                .userEmail(msg.getUser() != null ? msg.getUser().getEmail() : null)
                .userNickname(msg.getUser() != null ? msg.getUser().getNickname() : null)
                .createdAt(msg.getCreatedAt())
                .build();
    }
}