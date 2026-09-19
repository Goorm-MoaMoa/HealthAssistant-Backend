package MoaMoa.example.HealthAssistant.scheduler;

import MoaMoa.example.HealthAssistant.service.analysis.OutboxPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;

@Slf4j
@RequiredArgsConstructor
public class OutboxPublishScheduler {
    private final OutboxPublisher publisher;

    @Scheduled(fixedDelayString = "${analysis.outbox.poll-delay-ms:5000}", scheduler = "outboxTaskScheduler")
    public void publishPending() {
        try {
            for (int i = 0; i < 10; i++) {
                if (!publisher.publishOne()) break;
            }
        } catch (RuntimeException e) {
            log.error("Outbox batch interrupted: errorType={}", e.getClass().getSimpleName());
        }
    }
}
