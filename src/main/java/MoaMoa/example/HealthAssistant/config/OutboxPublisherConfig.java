package MoaMoa.example.HealthAssistant.config;

import MoaMoa.example.HealthAssistant.repository.AnalysisOutboxRepository;
import MoaMoa.example.HealthAssistant.scheduler.OutboxPublishScheduler;
import MoaMoa.example.HealthAssistant.service.analysis.OutboxPublisher;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;

@Configuration
@ConditionalOnProperty(name = "analysis.outbox.enabled", havingValue = "true")
public class OutboxPublisherConfig {
    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean(name = "taskScheduler")
    public org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler taskScheduler() {
        var scheduler = new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("analysis-batch-");
        return scheduler;
    }

    @Bean
    public org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler outboxTaskScheduler() {
        var scheduler = new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("outbox-publisher-");
        return scheduler;
    }

    @Bean(destroyMethod = "close")
    public SqsClient outboxSqsClient(@Value("${analysis.outbox.region}") String region) {
        if (region.isBlank()) throw new IllegalArgumentException("analysis.outbox.region is required");
        return SqsClient.builder().region(Region.of(region))
                .overrideConfiguration(c -> c.apiCallAttemptTimeout(Duration.ofSeconds(3))
                        .apiCallTimeout(Duration.ofSeconds(8))).build();
    }

    @Bean
    public OutboxPublisher outboxPublisher(AnalysisOutboxRepository repository, SqsClient outboxSqsClient,
            Clock analysisClock, @Value("${analysis.outbox.queue-url}") String queueUrl) {
        if (queueUrl.isBlank() || !queueUrl.startsWith("https://") || queueUrl.endsWith(".fifo")) {
            throw new IllegalArgumentException("analysis.outbox.queue-url must be an HTTPS Standard SQS queue URL");
        }
        return new OutboxPublisher(repository, outboxSqsClient, analysisClock, queueUrl);
    }

    @Bean
    public OutboxPublishScheduler outboxPublishScheduler(OutboxPublisher publisher) {
        return new OutboxPublishScheduler(publisher);
    }
}
