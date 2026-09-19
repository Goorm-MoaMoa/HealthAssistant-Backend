package MoaMoa.example.HealthAssistant.config;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.*;
@Configuration
public class AnalysisClockConfig {
    @Bean public Clock analysisClock() { return Clock.system(ZoneId.of("Asia/Seoul")); }
}
