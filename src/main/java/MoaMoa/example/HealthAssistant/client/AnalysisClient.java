package MoaMoa.example.HealthAssistant.client;

import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisRequestDto;
import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisResponseDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Slf4j
@Component
public class AnalysisClient {

    private final RestClient restClient;
    
    @Value("${analysis.server.url:http://localhost:5000/analyze}")
    private String analysisServerUrl;

    @Value("${analysis.server.secret:my-super-secret-key}")
    private String secretKey;

    public AnalysisClient() {
        // 15초 타임아웃 설정
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(15000);
        requestFactory.setReadTimeout(15000);

        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    public AnalysisResponseDto requestAnalysis(AnalysisRequestDto requestDto) {
        int maxRetries = 2;
        int attempt = 0;

        while (attempt <= maxRetries) {
            try {
                log.info("분석 서버 호출 시도 ({} / {})...", attempt + 1, maxRetries + 1);
                return restClient.post()
                        .uri(analysisServerUrl)
                        .header("X-Internal-Secret", secretKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(requestDto)
                        .retrieve()
                        .body(AnalysisResponseDto.class);
            } catch (RestClientException e) {
                attempt++;
                log.error("분석 서버 호출 실패 ({} / {}): {}", attempt, maxRetries + 1, e.getMessage());
                
                if (attempt > maxRetries) {
                    log.error("분석 서버 호출 최대 재시도 횟수 초과. 통신을 포기합니다.");
                    throw new RuntimeException("AI 분석 서버가 현재 혼잡하거나 응답하지 않습니다. 잠시 후 다시 시도해 주세요.");
                }
                
                // 재시도 전 1초 대기 (백오프)
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("분석 요청 중단됨");
                }
            }
        }
        throw new RuntimeException("AI 분석 서버 오류");
    }
}
