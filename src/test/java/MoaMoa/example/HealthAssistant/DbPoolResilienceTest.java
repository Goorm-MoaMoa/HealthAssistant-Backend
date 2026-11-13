package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.client.AnalysisClient;
import MoaMoa.example.HealthAssistant.dto.ErrorResponseDto;
import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisResponseDto;
import MoaMoa.example.HealthAssistant.entity.record.WearableMetric;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.exception.GlobalExceptionHandler;
import MoaMoa.example.HealthAssistant.repository.AnalysisResultRepository;
import MoaMoa.example.HealthAssistant.repository.InbodyRecordRepository;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import MoaMoa.example.HealthAssistant.repository.WearableMetricRepository;
import MoaMoa.example.HealthAssistant.service.admin.ErrorLogService;
import MoaMoa.example.HealthAssistant.service.analysis.AnalysisService;
import MoaMoa.example.HealthAssistant.service.analysis.CoachingService;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.StringReader;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLTransientConnectionException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class DbPoolResilienceTest {

    @Test
    public void prodPropertiesShouldConfigureHikariPoolProtection() throws Exception {
        System.out.println("======================================================================");
        System.out.println("[SCENARIO-69 AFTER] DB Connection Pool Resilience Verification");
        System.out.println("======================================================================");

        Properties props = new Properties();
        try (var reader = new java.io.InputStreamReader(
                new ClassPathResource("application-prod.properties").getInputStream(),
                java.nio.charset.StandardCharsets.UTF_8)) {
            props.load(reader);
        }

        assertEquals("15", props.getProperty("spring.datasource.hikari.maximum-pool-size"));
        assertEquals("5", props.getProperty("spring.datasource.hikari.minimum-idle"));
        assertEquals("3000", props.getProperty("spring.datasource.hikari.connection-timeout"));
        assertEquals("5000", props.getProperty("spring.datasource.hikari.leak-detection-threshold"));
        assertEquals("1500000", props.getProperty("spring.datasource.hikari.max-lifetime"));
        assertEquals("300000", props.getProperty("spring.datasource.hikari.keepalive-time"));

        System.out.println("[PASS 1] application-prod.properties HikariCP protection verified "
                + "(maxPool=15, minIdle=5, connTimeout=3000ms, leakThreshold=5000ms)");
    }

    @Test
    public void analysisServiceShouldReleaseDbConnectionBeforeExternalAiHttpCall() throws Exception {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:h2:mem:afterpool;DB_CLOSE_DELAY=-1");
        config.setUsername("sa");
        config.setPassword("");
        // Pool size = 1: Before 코드였다면 외부 AI 호출 중 1개 커넥션을 점유해 다른 API가 100% 타임아웃 발생
        config.setMaximumPoolSize(1);
        config.setConnectionTimeout(1500);

        try (HikariDataSource ds = new HikariDataSource(config)) {
            TransactionTemplate txTemplate = new TransactionTemplate(new DataSourceTransactionManager(ds));

            UserRepository userRepo = mock(UserRepository.class);
            WearableMetricRepository wearableRepo = mock(WearableMetricRepository.class);
            InbodyRecordRepository inbodyRepo = mock(InbodyRecordRepository.class);
            AnalysisResultRepository resultRepo = mock(AnalysisResultRepository.class);
            CoachingService coachingService = mock(CoachingService.class);
            AnalysisClient analysisClient = mock(AnalysisClient.class);

            User user = User.builder().userId(UUID.randomUUID()).email("pooltest@moamoa.test").nickname("tester").build();
            WearableMetric metric = WearableMetric.builder().user(user).recordDate(LocalDate.now()).activeCalories(400).sleepDurationMinutes(420).avgHeartRate(70).build();

            when(userRepo.findByEmail("pooltest@moamoa.test")).thenReturn(Optional.of(user));
            when(userRepo.lockByEmail("pooltest@moamoa.test")).thenReturn(Optional.of(user));
            when(wearableRepo.findByUserAndRecordDate(any(), any())).thenReturn(Optional.of(metric));
            when(inbodyRepo.findTopByUserOrderByMeasuredDateDesc(any())).thenReturn(Optional.empty());
            when(resultRepo.findByUserAndTargetDate(any(), any())).thenReturn(Optional.empty());
            when(resultRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            when(analysisClient.requestAnalysis(any())).thenAnswer(inv -> {
                // 외부 AI 서버 호출 중에는 DB 커넥션이 풀에 완전히 반환되어 active=0 이어야 함
                int activeDuringExternalIo = ds.getHikariPoolMXBean().getActiveConnections();
                assertEquals(0, activeDuringExternalIo, "외부 AI 호출 중에는 DB 커넥션을 점유하지 않아야 함");

                // 동일 pool(size=1)에서 다른 경량 조회 API가 지연 없이 즉시 커넥션을 빌려 실행 가능해야 함
                try (Connection c = ds.getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT 1")) {
                    assertTrue(rs.next());
                    assertEquals(1, rs.getInt(1));
                }
                return AnalysisResponseDto.builder().fatigueScore(25).fatigueLevel("LOW").build();
            });

            AnalysisService analysisService = new AnalysisService(
                    userRepo, wearableRepo, inbodyRepo, resultRepo, analysisClient, coachingService, txTemplate);

            AnalysisResponseDto result = analysisService.analyzeHealthData("pooltest@moamoa.test");
            assertEquals(25, result.getFatigueScore());
            assertEquals(0, ds.getHikariPoolMXBean().getActiveConnections());
            System.out.println("[PASS 2] AnalysisService released DB connection before external AI HTTP call "
                    + "(activeDuringAI=0 on size=1 pool, concurrent lightweight SELECT 1 succeeded)");
        }
    }

    @Test
    public void poolExhaustionShouldFailFastAndReturnHttp503WithoutSecondaryDbWrite() throws Exception {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:h2:mem:failfastpool;DB_CLOSE_DELAY=-1");
        config.setUsername("sa");
        config.setPassword("");
        config.setMaximumPoolSize(1);
        config.setConnectionTimeout(1000);

        try (HikariDataSource ds = new HikariDataSource(config);
             Connection held = ds.getConnection()) {
            long startMs = System.currentTimeMillis();
            assertThrows(SQLTransientConnectionException.class, ds::getConnection);
            long elapsedMs = System.currentTimeMillis() - startMs;
            assertTrue(elapsedMs < 2500, "Fail-fast connection-timeout 내 신속히 예외가 발생해야 함");
            System.out.println("[PASS 3] Fail-fast timeout verified (exhausted pool failed in " + elapsedMs + "ms)");
        }

        ErrorLogService errorLogService = mock(ErrorLogService.class);
        GlobalExceptionHandler handler = new GlobalExceptionHandler(errorLogService);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/users/me");

        ResponseEntity<ErrorResponseDto> resp = handler.handleDbPoolExhausted(
                new CannotGetJdbcConnectionException("Failed to obtain JDBC Connection",
                        new SQLTransientConnectionException("HikariPool-1 - Connection is not available")),
                req);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, resp.getStatusCode());
        assertNotNull(resp.getBody());
        assertEquals("DB_POOL_EXHAUSTED", resp.getBody().getError());
        verifyNoInteractions(errorLogService);
        System.out.println("[PASS 4] GlobalExceptionHandler isolated DB pool exhaustion as HTTP 503 "
                + "(code=DB_POOL_EXHAUSTED, no secondary DB ErrorLog write)");
        System.out.println("======================================================================");
    }
}
