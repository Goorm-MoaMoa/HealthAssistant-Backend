package MoaMoa.example.HealthAssistant.service.analysis;

import MoaMoa.example.HealthAssistant.dto.analysis.CoachingMessageDto;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisResult;
import MoaMoa.example.HealthAssistant.entity.analysis.CoachingMessage;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.CoachingMessageRepository;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class CoachingService {

    private final CoachingMessageRepository coachingMessageRepository;
    private final UserRepository userRepository;

    /**
     * AI 분석 결과를 기반으로 코칭 메시지를 자동 생성합니다.
     * AnalysisService에서 분석 완료 후 호출됩니다.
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

    // ── 코칭 메시지 자동 생성 로직 ──

    /**
     * 분석 결과에서 가장 취약한 영역을 카테고리로 선정
     */
    private String determineCategory(AnalysisResult result) {
        if ("POOR".equals(result.getSleepStatus())) return "SLEEP";
        if ("POOR".equals(result.getActivityStatus())) return "ACTIVITY";
        if ("ABNORMAL".equals(result.getHeartRateStatus())) return "HEART_RATE";
        if ("POOR".equals(result.getBodyStatus())) return "BODY";
        if (result.getFatigueScore() != null && result.getFatigueScore() >= 70) return "FATIGUE";
        return "GENERAL";
    }

    /**
     * 분석 결과를 기반으로 맞춤형 코칭 메시지 생성
     * (추후 실제 AI 서버 연동 시 이 로직을 AI 응답으로 대체 가능)
     */
    private String generateCoachingMessage(AnalysisResult result) {
        StringBuilder sb = new StringBuilder();
        int score = result.getFatigueScore() != null ? result.getFatigueScore() : 0;

        // 피로도 기반 인사
        if (score >= 80) {
            sb.append("⚠️ 오늘 피로도가 매우 높습니다(").append(score).append("점). ");
        } else if (score >= 60) {
            sb.append("😐 오늘 피로도가 다소 높은 편입니다(").append(score).append("점). ");
        } else if (score >= 40) {
            sb.append("🙂 오늘 컨디션이 보통입니다(").append(score).append("점). ");
        } else {
            sb.append("😊 오늘 컨디션이 좋습니다(").append(score).append("점)! ");
        }

        // 영역별 맞춤 조언
        if ("POOR".equals(result.getSleepStatus())) {
            sb.append("수면 시간이 부족해요. 오늘은 일찍 취침하여 7시간 이상 수면을 취해보세요. ");
        }
        if ("POOR".equals(result.getActivityStatus())) {
            sb.append("활동량이 부족합니다. 가벼운 산책이나 스트레칭으로 몸을 움직여 보세요. ");
        }
        if ("GOOD".equals(result.getActivityStatus()) && score >= 70) {
            sb.append("활동량은 충분하지만 피로가 누적되어 있어요. 오늘은 무리한 운동보다 가벼운 회복 운동을 추천합니다. ");
        }

        // 추천 요약이 있으면 추가
        if (result.getRecommendationSummary() != null && !result.getRecommendationSummary().isEmpty()) {
            sb.append(result.getRecommendationSummary());
        }

        return sb.toString().trim();
    }

    private CoachingMessageDto toDto(CoachingMessage msg) {
        return CoachingMessageDto.builder()
                .coachingMessageId(msg.getCoachingMessageId())
                .category(msg.getCategory())
                .message(msg.getMessage())
                .analysisResultId(msg.getAnalysisResult() != null ? msg.getAnalysisResult().getAnalysisResultId() : null)
                .fatigueScore(msg.getAnalysisResult() != null ? msg.getAnalysisResult().getFatigueScore() : null)
                .createdAt(msg.getCreatedAt())
                .build();
    }
}
