package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.entity.analysis.*;
import MoaMoa.example.HealthAssistant.repository.AnalysisOutboxRepository;
import MoaMoa.example.HealthAssistant.service.analysis.OutboxPublisher;
import java.time.*;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@Import(OutboxPublisherPostgresTest.PublisherConfig.class)
class OutboxPublisherPostgresTest extends AnalysisJobPostgresTest {
    @org.springframework.boot.test.context.TestConfiguration
    static class PublisherConfig {
        @Bean SqsClient sqs() { return mock(SqsClient.class); }
        @Bean OutboxPublisher publisher(AnalysisOutboxRepository repo, SqsClient sqs, Clock clock) {
            return new OutboxPublisher(repo, sqs, clock, "https://sqs.ap-northeast-2.amazonaws.com/000000000000/test");
        }
    }
    @Autowired OutboxPublisher publisher;
    @Autowired SqsClient sqs;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoSpyBean Clock clock;
    @MockitoSpyBean AnalysisOutboxRepository outboxSpy;

    @BeforeEach void resetPublisher() {
        reset(sqs, clock, outboxSpy);
        when(sqs.sendMessage(any(SendMessageRequest.class)))
                .thenReturn(SendMessageResponse.builder().messageId("test-message").build());
    }
    private AnalysisOutbox pending() {
        var job = jobs.saveAndFlush(new AnalysisJob(UUID.randomUUID(), UUID.randomUUID(),
                LocalDate.now(clock), clock.instant(), UUID.randomUUID().toString()));
        return outbox.saveAndFlush(new AnalysisOutbox(job, "{\"jobId\":\"" + job.getJobId() + "\"}"));
    }

    @Test void sendsExactPayloadAndDoesNotResendCommittedEvent() {
        var item = pending();
        assertThat(publisher.publishOne()).isTrue();
        var saved = outbox.findById(item.getEventId()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(AnalysisOutbox.Status.SENT);
        assertThat(saved.getSentAt()).isEqualTo(clock.instant());
        assertThat(saved.getAttemptCount()).isEqualTo(1);
        assertThat(publisher.publishOne()).isFalse();
        verify(sqs).sendMessage(argThat((SendMessageRequest req) -> req.messageBody().equals(item.getPayload())));
    }

    @Test void failedSendWaitsThenRetriesSameMessage() {
        var item = pending(); var now = clock.instant();
        when(sqs.sendMessage(any(SendMessageRequest.class)))
                .thenThrow(SqsException.builder().message("do not retain sensitive details").build())
                .thenReturn(SendMessageResponse.builder().messageId("retry").build());
        assertThat(publisher.publishOne()).isTrue();
        var saved = outbox.findById(item.getEventId()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(AnalysisOutbox.Status.PENDING);
        assertThat(saved.getLastError()).isEqualTo("SqsException");
        assertThat(saved.getNextAttemptAt()).isEqualTo(now.plusSeconds(5));
        assertThat(publisher.publishOne()).isFalse();
        doReturn(now.plusSeconds(5)).when(clock).instant();
        assertThat(publisher.publishOne()).isTrue();
        assertThat(outbox.findById(item.getEventId()).orElseThrow().getAttemptCount()).isEqualTo(2);
        verify(sqs, times(2)).sendMessage(any(SendMessageRequest.class));
    }

    @Test void dbFailureAfterSendKeepsEventForAtLeastOnceRetry() {
        var item = pending();
        doThrow(new IllegalStateException("DB flush failed")).when(outboxSpy).flush();
        assertThatThrownBy(() -> publisher.publishOne()).isInstanceOf(IllegalStateException.class);
        assertThat(outbox.findById(item.getEventId()).orElseThrow().getStatus()).isEqualTo(AnalysisOutbox.Status.PENDING);
        reset(outboxSpy);
        assertThat(publisher.publishOne()).isTrue();
        verify(sqs, times(2)).sendMessage(any(SendMessageRequest.class));
    }

    @Test void failedEventDoesNotBlockOtherReadyEvent() {
        pending(); pending();
        when(sqs.sendMessage(any(SendMessageRequest.class)))
                .thenThrow(software.amazon.awssdk.core.exception.SdkClientException.create("network unavailable"))
                .thenReturn(SendMessageResponse.builder().messageId("next-message").build());
        assertThat(publisher.publishOne()).isTrue();
        assertThat(publisher.publishOne()).isTrue();
        assertThat(publisher.publishOne()).isFalse();
        assertThat(outbox.findAll()).filteredOn(e -> e.getStatus() == AnalysisOutbox.Status.SENT).hasSize(1);
        assertThat(outbox.findAll()).filteredOn(e -> e.getStatus() == AnalysisOutbox.Status.PENDING)
                .singleElement().satisfies(e -> {
                    assertThat(e.getLastError()).isEqualTo("SdkClientException");
                    assertThat(e.getNextAttemptAt()).isEqualTo(clock.instant().plusSeconds(5));
                });
        verify(sqs, times(2)).sendMessage(any(SendMessageRequest.class));
    }

    @Test void skipsRowLockedByAnotherPublisher() throws Exception {
        var item = pending();
        var locked = new CountDownLatch(1); var release = new CountDownLatch(1);
        var pool = Executors.newSingleThreadExecutor();
        try {
            var holder = pool.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                jdbc.queryForList("select event_id from analysis_outbox where event_id = ? for update", item.getEventId());
                locked.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("test timed out"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
                return null;
            }));
            assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(publisher.publishOne()).isFalse();
            verifyNoInteractions(sqs);
            release.countDown(); holder.get(5, TimeUnit.SECONDS);
            assertThat(publisher.publishOne()).isTrue();
        } finally { release.countDown(); pool.shutdownNow(); }
    }
}
