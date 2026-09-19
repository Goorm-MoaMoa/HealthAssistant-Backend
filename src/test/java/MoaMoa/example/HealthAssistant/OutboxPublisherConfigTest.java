package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.config.OutboxPublisherConfig;
import MoaMoa.example.HealthAssistant.service.analysis.OutboxPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.services.sqs.SqsClient;
import static org.assertj.core.api.Assertions.*;

class OutboxPublisherConfigTest {
    @org.springframework.context.annotation.Configuration
    @org.springframework.scheduling.annotation.EnableScheduling
    static class SchedulingEnabled {}

    @Test void enabledConfigurationActuallyPollsOnDedicatedScheduler() {
        var polled = new java.util.concurrent.CountDownLatch(1);
        var thread = new java.util.concurrent.atomic.AtomicReference<String>();
        var repo = org.mockito.Mockito.mock(MoaMoa.example.HealthAssistant.repository.AnalysisOutboxRepository.class);
        org.mockito.Mockito.when(repo.lockNextReady(org.mockito.ArgumentMatchers.any())).thenAnswer(call -> {
            thread.set(Thread.currentThread().getName());
            polled.countDown();
            return java.util.Optional.empty();
        });
        new ApplicationContextRunner()
                .withUserConfiguration(OutboxPublisherConfig.class, SchedulingEnabled.class)
                .withBean(MoaMoa.example.HealthAssistant.repository.AnalysisOutboxRepository.class, () -> repo)
                .withBean(java.time.Clock.class, java.time.Clock::systemUTC)
                .withPropertyValues("analysis.outbox.enabled=true", "analysis.outbox.region=ap-northeast-2",
                        "analysis.outbox.queue-url=https://sqs.ap-northeast-2.amazonaws.com/000000000000/test")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(SqsClient.class).hasSingleBean(OutboxPublisher.class);
                    assertThat(context.getBean("taskScheduler")).isNotSameAs(context.getBean("outboxTaskScheduler"));
                    assertThat(polled.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
                    assertThat(thread.get()).startsWith("outbox-publisher-");
                });
    }

    @Test void blockedBatchDoesNotBlockOutboxScheduler() throws Exception {
        var config = new OutboxPublisherConfig();
        var batch = config.taskScheduler();
        var publisher = config.outboxTaskScheduler();
        batch.initialize(); publisher.initialize();
        var started = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        try {
            batch.submit(() -> {
                started.countDown();
                try { release.await(); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            });
            assertThat(started.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            assertThat(publisher.submit(() -> "sent").get(5, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo("sent");
            var scheduled = MoaMoa.example.HealthAssistant.scheduler.OutboxPublishScheduler.class
                    .getMethod("publishPending").getAnnotation(org.springframework.scheduling.annotation.Scheduled.class);
            assertThat(scheduled.scheduler()).isEqualTo("outboxTaskScheduler");
        } finally { release.countDown(); batch.shutdown(); publisher.shutdown(); }
    }

    @Test void disabledByDefaultWithoutAwsConfiguration() {
        new ApplicationContextRunner().withUserConfiguration(OutboxPublisherConfig.class).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(SqsClient.class).doesNotHaveBean(OutboxPublisher.class);
        });
    }
}
