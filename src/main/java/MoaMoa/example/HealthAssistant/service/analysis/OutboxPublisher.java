package MoaMoa.example.HealthAssistant.service.analysis;

import MoaMoa.example.HealthAssistant.repository.AnalysisOutboxRepository;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

/** One short transaction per message. Delivery is at least once, not exactly once. */
@Slf4j
@RequiredArgsConstructor
public class OutboxPublisher {
    private final AnalysisOutboxRepository outbox;
    private final SqsClient sqs;
    private final Clock clock;
    private final String queueUrl;

    @Transactional
    public boolean publishOne() {
        var candidate = outbox.lockNextReady(clock.instant());
        if (candidate.isEmpty()) return false;
        var event = candidate.get();
        try {
            sqs.sendMessage(SendMessageRequest.builder().queueUrl(queueUrl)
                    .messageBody(event.getPayload()).build());
        } catch (SdkException e) {
            event.recordFailure(clock.instant(), e.getClass().getSimpleName());
            outbox.flush();
            log.warn("Outbox send failed: eventId={}, attempt={}, nextAttemptAt={}",
                    event.getEventId(), event.getAttemptCount(), event.getNextAttemptAt());
            return true;
        }
        event.markSent(clock.instant());
        outbox.flush();
        // If commit fails after SQS accepted this event, the next run may send it again.
        // The worker must deduplicate by the jobId carried in the payload.
        return true;
    }
}
