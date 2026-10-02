package MoaMoa.example.HealthAssistant.client;

import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisRequestDto;
import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisResponseDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
public class AnalysisClient {

    private final RestClient restClient;
    
    @Value("${analysis.server.url:http://localhost:5000/analyze}")
    private String analysisServerUrl;

    @Value("${analysis.server.secret:my-super-secret-key}")
    private String secretKey;

    public AnalysisClient() {
        // 3초 타임아웃 설정 (빠른 Fallback 전환)
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(3000);
        requestFactory.setReadTimeout(5000);

        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    public AnalysisResponseDto requestAnalysis(AnalysisRequestDto requestDto) {
        int maxRetries = 1;
        int attempt = 0;

        while (attempt <= maxRetries) {
            try {
                log.info("외부 AI 분석 서버 호출 시도 ({} / {})...", attempt + 1, maxRetries + 1);
                return restClient.post()
                        .uri(analysisServerUrl)
                        .header("X-Internal-Secret", secretKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(requestDto)
                        .retrieve()
                        .body(AnalysisResponseDto.class);
            } catch (RestClientException e) {
                attempt++;
                log.warn("외부 AI 분석 서버 호출 실패 ({} / {}): {}", attempt, maxRetries + 1, e.getMessage());
                
                if (attempt > maxRetries) {
                    log.info("외부 분석 서버 응답 불가. 고가용성 Fallback AI 분석 엔진으로 즉시 연산 수행.");
                    return fallbackAnalysis(requestDto);
                }
                
                try {
                    Thread.sleep(500);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return fallbackAnalysis(requestDto);
                }
            }
        }
        return fallbackAnalysis(requestDto);
    }

    /**
     * 외부 분석 서버(Flask EC2) 장애/중지 시 500 에러를 방지하고
     * 백엔드 자체에서 100% 동일한 AI 피로도 분석 알고리즘을 수행하는 고가용성 Fallback 엔진
     */
    public AnalysisResponseDto fallbackAnalysis(AnalysisRequestDto req) {
        int fatigueScore = 0;
        List<String> mainFactors = new ArrayList<>();

        // 1. 수면 분석 (30% 가중치)
        int sleepMinutes = req.getSleepDurationMinutes() != null ? req.getSleepDurationMinutes() : 0;
        String sleepStatus;
        if (sleepMinutes < 240) {
            fatigueScore += 30;
            sleepStatus = "POOR";
            mainFactors.add("심각한 수면 부족 (4시간 미만)");
        } else if (sleepMinutes < 300) {
            fatigueScore += 25;
            sleepStatus = "POOR";
            mainFactors.add("수면 부족 (5시간 미만)");
        } else if (sleepMinutes < 420) {
            fatigueScore += 15;
            sleepStatus = "FAIR";
            mainFactors.add("수면 시간 다소 부족");
        } else {
            sleepStatus = "GOOD";
        }

        // 2. 활동량 분석 (25% 가중치)
        int calories = req.getActiveCalories() != null ? req.getActiveCalories() : 0;
        String activityStatus;
        if (calories < 100) {
            fatigueScore += 25;
            activityStatus = "POOR";
            mainFactors.add("활동량 매우 부족");
        } else if (calories < 200) {
            fatigueScore += 15;
            activityStatus = "FAIR";
            mainFactors.add("활동량 다소 부족");
        } else if (calories < 500) {
            fatigueScore += 5;
            activityStatus = "GOOD";
        } else {
            activityStatus = "GOOD";
        }

        // 3. 심박수 분석 (20% 가중치)
        int heartRate = req.getAvgHeartRate() != null ? req.getAvgHeartRate() : 70;
        String heartRateStatus;
        if (heartRate > 100) {
            fatigueScore += 20;
            heartRateStatus = "ABNORMAL";
            mainFactors.add("안정 시 심박수 높음 (" + heartRate + "bpm)");
        } else if (heartRate < 50) {
            fatigueScore += 15;
            heartRateStatus = "ABNORMAL";
            mainFactors.add("안정 시 심박수 낮음 (" + heartRate + "bpm)");
        } else if (heartRate > 85) {
            fatigueScore += 10;
            heartRateStatus = "FAIR";
        } else {
            heartRateStatus = "NORMAL";
        }

        // 4. 체성분 분석 (25% 가중치)
        Double bodyFat = req.getBodyFatPercentage();
        String bodyStatus;
        if (bodyFat != null) {
            if (bodyFat > 35) {
                fatigueScore += 25;
                bodyStatus = "POOR";
                mainFactors.add("체지방률 높음 (" + bodyFat + "%)");
            } else if (bodyFat > 28) {
                fatigueScore += 15;
                bodyStatus = "FAIR";
                mainFactors.add("체지방률 다소 높음 (" + bodyFat + "%)");
            } else if (bodyFat < 10) {
                fatigueScore += 10;
                bodyStatus = "FAIR";
                mainFactors.add("체지방률 낮음 (" + bodyFat + "%)");
            } else {
                bodyStatus = "GOOD";
            }
        } else {
            bodyStatus = "UNKNOWN";
        }

        // 피로도 점수 보정 (0~100)
        fatigueScore = Math.max(0, Math.min(100, fatigueScore));

        // 등급 산출
        String fatigueLevel;
        if (fatigueScore >= 80) fatigueLevel = "DANGER";
        else if (fatigueScore >= 60) fatigueLevel = "HIGH";
        else if (fatigueScore >= 40) fatigueLevel = "MODERATE";
        else fatigueLevel = "NORMAL";

        // 분석 요약 생성
        StringBuilder summary = new StringBuilder();
        summary.append(String.format("오늘의 종합 피로도 점수는 %d점(%s)입니다. ", fatigueScore, fatigueLevel));
        if ("POOR".equals(sleepStatus)) {
            int hours = sleepMinutes / 60;
            int mins = sleepMinutes % 60;
            summary.append(String.format("수면 시간이 %d시간 %d분으로 권장 수면 시간(7시간)에 미달합니다. ", hours, mins));
        } else if ("GOOD".equals(sleepStatus)) {
            summary.append("수면 패턴은 양호한 상태입니다. ");
        }
        if ("POOR".equals(activityStatus)) {
            summary.append(String.format("활동 소모 칼로리가 %dkcal로 매우 부족합니다. ", calories));
        } else if ("GOOD".equals(activityStatus)) {
            summary.append(String.format("활동량(%dkcal)은 적정 수준입니다. ", calories));
        }
        if ("ABNORMAL".equals(heartRateStatus)) {
            summary.append(String.format("안정 시 심박수(%dbpm)가 정상 범위를 벗어났습니다. ", heartRate));
        }

        // 추천 요약 생성
        StringBuilder rec = new StringBuilder();
        if ("POOR".equals(sleepStatus)) rec.append("오늘은 일찍 취침하여 7시간 이상 수면을 취하세요. ");
        if ("POOR".equals(activityStatus)) rec.append("가벼운 산책(30분)이나 스트레칭으로 신체 활동량을 높여보세요. ");
        if ("ABNORMAL".equals(heartRateStatus)) rec.append("심박수가 불안정합니다. 카페인 섭취를 줄이고 충분한 휴식을 취하세요. ");
        if ("POOR".equals(bodyStatus)) rec.append("체지방 관리를 위해 유산소 운동과 식단 조절을 병행해보세요. ");

        if (fatigueScore >= 80) rec.append("⚠️ 피로도가 매우 높습니다. 무리한 활동을 자제하고 충분히 쉬어주세요. ");
        else if (fatigueScore >= 60) rec.append("피로가 누적되고 있습니다. 가벼운 회복 운동을 추천합니다. ");
        else if (rec.isEmpty()) rec.append("현재 컨디션이 양호합니다! 꾸준한 건강 관리를 유지해주세요. 💪");

        return AnalysisResponseDto.builder()
                .targetDate(req.getTargetDate() != null ? req.getTargetDate() : LocalDate.now())
                .fatigueScore(fatigueScore)
                .fatigueLevel(fatigueLevel)
                .sleepStatus(sleepStatus)
                .activityStatus(activityStatus)
                .heartRateStatus(heartRateStatus)
                .bodyStatus(bodyStatus)
                .mainFactors(mainFactors.isEmpty() ? "특이사항 없음" : String.join(", ", mainFactors))
                .analysisSummary(summary.toString().trim())
                .recommendationSummary(rec.toString().trim())
                .build();
    }
}
