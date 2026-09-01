package MoaMoa.example.HealthAssistant.scheduler;

import MoaMoa.example.HealthAssistant.entity.record.WearableMetric;
import MoaMoa.example.HealthAssistant.repository.WearableMetricRepository;
import MoaMoa.example.HealthAssistant.service.analysis.AnalysisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class AnalysisBatchScheduler {

    private final WearableMetricRepository wearableMetricRepository;
    private final AnalysisService analysisService;

    /**
     * 매일 아침 07:00에 전날/당일 웨어러블 데이터가 있는 사용자들을 대상으로 자동 분석 및 코칭 메시지 생성
     */
    @Scheduled(cron = "0 0 7 * * *")
    public void runDailyHealthAnalysisBatch() {
        LocalDate today = LocalDate.now();
        log.info(">>> [일일 건강 분석 배치 시작] 기준일자: {}", today);

        List<WearableMetric> metrics = wearableMetricRepository.findByRecordDate(today);
        int success = 0;
        int fail = 0;

        for (WearableMetric metric : metrics) {
            try {
                String email = metric.getUser().getEmail();
                analysisService.analyzeHealthData(email);
                success++;
            } catch (Exception e) {
                log.error("유저 {} 분석 배치 실패: {}", metric.getUser().getEmail(), e.getMessage());
                fail++;
            }
        }

        log.info(">>> [일일 건강 분석 배치 완료] 총 대상: {}건, 성공: {}건, 실패: {}건", metrics.size(), success, fail);
    }
}
