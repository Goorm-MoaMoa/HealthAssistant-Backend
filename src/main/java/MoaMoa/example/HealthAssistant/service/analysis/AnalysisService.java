package MoaMoa.example.HealthAssistant.service.analysis;

import MoaMoa.example.HealthAssistant.client.AnalysisClient;
import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisRequestDto;
import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisResponseDto;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisResult;
import MoaMoa.example.HealthAssistant.entity.record.InbodyRecord;
import MoaMoa.example.HealthAssistant.entity.record.WearableMetric;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.AnalysisResultRepository;
import MoaMoa.example.HealthAssistant.repository.InbodyRecordRepository;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import MoaMoa.example.HealthAssistant.repository.WearableMetricRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnalysisService {

    private final UserRepository userRepository;
    private final WearableMetricRepository wearableMetricRepository;
    private final InbodyRecordRepository inbodyRecordRepository;
    private final AnalysisResultRepository analysisResultRepository;
    private final AnalysisClient analysisClient;
    private final CoachingService coachingService;
    private final TransactionTemplate transactionTemplate;

    /**
     * DB 커넥션 풀 고갈 방지를 위해 외부 AI 분석 서버 HTTP 호출을 트랜잭션 밖으로 분리한다.
     */
    public AnalysisResponseDto analyzeHealthData(String email) {
        LocalDate today = LocalDate.now();

        // 1. 짧은 읽기 트랜잭션으로 분석 입력 데이터만 조회 후 DB 커넥션 즉시 반환
        AnalysisRequestDto requestDto = transactionTemplate.execute(status -> {
            User user = userRepository.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

            WearableMetric todayWearable = wearableMetricRepository.findByUserAndRecordDate(user, today)
                    .orElseThrow(() -> new IllegalArgumentException("오늘 측정된 웨어러블 데이터가 없습니다. 먼저 웨어러블 데이터를 동기화해 주세요."));

            InbodyRecord latestInbody = inbodyRecordRepository.findTopByUserOrderByMeasuredDateDesc(user)
                    .orElse(null);

            return AnalysisRequestDto.builder()
                    .userEmail(user.getEmail())
                    .targetDate(today)
                    .activeCalories(todayWearable.getActiveCalories())
                    .sleepDurationMinutes(todayWearable.getSleepDurationMinutes())
                    .avgHeartRate(todayWearable.getAvgHeartRate())
                    .weight(latestInbody != null ? latestInbody.getWeight() : null)
                    .bodyFatPercentage(latestInbody != null ? latestInbody.getBodyFatPercentage() : null)
                    .skeletalMuscleMass(latestInbody != null ? latestInbody.getSkeletalMuscleMass() : null)
                    .build();
        });

        // 2. 외부 분석 서버 통신 (트랜잭션 밖에서 실행 — DB 커넥션 및 행 락 미점유)
        log.info("유저 {} 의 데이터로 AI 분석 서버 호출 시작", email);
        AnalysisResponseDto responseDto = analysisClient.requestAnalysis(requestDto);
        log.info("AI 분석 결과 수신 완료: 피로도 점수 {}", responseDto.getFatigueScore());

        // 3. 짧은 쓰기 트랜잭션으로 결과 및 코칭 메시지 저장
        transactionTemplate.executeWithoutResult(status -> {
            User user = userRepository.lockByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));
            WearableMetric todayWearable = wearableMetricRepository.findByUserAndRecordDate(user, today)
                    .orElseThrow(() -> new IllegalArgumentException("오늘 측정된 웨어러블 데이터가 없습니다. 먼저 웨어러블 데이터를 동기화해 주세요."));
            InbodyRecord latestInbody = inbodyRecordRepository.findTopByUserOrderByMeasuredDateDesc(user)
                    .orElse(null);

            AnalysisResult savedResult = saveOrUpdateAnalysisResult(user, today, todayWearable, latestInbody, responseDto);
            coachingService.createCoachingMessage(user, savedResult);
        });

        return responseDto;
    }

    AnalysisResult saveOrUpdateAnalysisResult(User user, LocalDate targetDate, WearableMetric metric, InbodyRecord inbody, AnalysisResponseDto dto) {
        Optional<AnalysisResult> existingResult = analysisResultRepository.findByUserAndTargetDate(user, targetDate);

        AnalysisResult result;
        if (existingResult.isPresent()) {
            result = existingResult.get();
            // 업데이트
            result.setWearableMetric(metric);
            result.setInbodyRecord(inbody);
            result.setFatigueScore(dto.getFatigueScore());
            result.setSleepStatus(dto.getSleepStatus());
            result.setActivityStatus(dto.getActivityStatus());
            result.setHeartRateStatus(dto.getHeartRateStatus());
            result.setBodyStatus(dto.getBodyStatus());
            result.setFatigueLevel(dto.getFatigueLevel());
            result.setMainFactors(dto.getMainFactors());
            result.setAnalysisSummary(dto.getAnalysisSummary());
            result.setRecommendationSummary(dto.getRecommendationSummary());
            result.setAnalysisDate(LocalDate.now());
        } else {
            // 신규 생성
            result = AnalysisResult.builder()
                    .user(user)
                    .wearableMetric(metric)
                    .inbodyRecord(inbody)
                    .targetDate(targetDate)
                    .analysisDate(LocalDate.now())
                    .fatigueScore(dto.getFatigueScore())
                    .sleepStatus(dto.getSleepStatus())
                    .activityStatus(dto.getActivityStatus())
                    .heartRateStatus(dto.getHeartRateStatus())
                    .bodyStatus(dto.getBodyStatus())
                    .fatigueLevel(dto.getFatigueLevel())
                    .mainFactors(dto.getMainFactors())
                    .analysisSummary(dto.getAnalysisSummary())
                    .recommendationSummary(dto.getRecommendationSummary())
                    .build();
        }

        return analysisResultRepository.save(result);
    }

    /**
     * 나의 분석 결과 이력 조회 (최신순)
     */
    @Transactional(readOnly = true)
    public java.util.List<MoaMoa.example.HealthAssistant.dto.analysis.AnalysisHistoryDto> getAnalysisHistory(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        return analysisResultRepository.findByUserOrderByTargetDateDesc(user)
                .stream()
                .map(this::toHistoryDto)
                .toList();
    }

    /**
     * 분석 결과 단건 상세 조회
     */
    @Transactional(readOnly = true)
    public MoaMoa.example.HealthAssistant.dto.analysis.AnalysisHistoryDto getAnalysisDetail(String email, Long analysisResultId) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        AnalysisResult result = analysisResultRepository.findById(analysisResultId)
                .orElseThrow(() -> new IllegalArgumentException("해당 분석 결과를 찾을 수 없습니다. ID: " + analysisResultId));

        // 본인의 분석 결과인지 검증
        if (!result.getUser().getUserId().equals(user.getUserId())) {
            throw new IllegalArgumentException("본인의 분석 결과만 조회할 수 있습니다.");
        }

        return toHistoryDto(result);
    }

    private MoaMoa.example.HealthAssistant.dto.analysis.AnalysisHistoryDto toHistoryDto(AnalysisResult result) {
        return MoaMoa.example.HealthAssistant.dto.analysis.AnalysisHistoryDto.builder()
                .analysisResultId(result.getAnalysisResultId())
                .targetDate(result.getTargetDate())
                .analysisDate(result.getAnalysisDate())
                .fatigueScore(result.getFatigueScore())
                .fatigueLevel(result.getFatigueLevel())
                .sleepStatus(result.getSleepStatus())
                .activityStatus(result.getActivityStatus())
                .heartRateStatus(result.getHeartRateStatus())
                .bodyStatus(result.getBodyStatus())
                .mainFactors(result.getMainFactors())
                .analysisSummary(result.getAnalysisSummary())
                .recommendationSummary(result.getRecommendationSummary())
                .createdAt(result.getCreatedAt())
                .build();
    }
}
