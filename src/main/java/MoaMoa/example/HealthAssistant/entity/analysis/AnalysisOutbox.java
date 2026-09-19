package MoaMoa.example.HealthAssistant.entity.analysis;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "analysis_outbox", indexes = @Index(name = "idx_analysis_outbox_pending", columnList = "status,created_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AnalysisOutbox {
    public enum Status { PENDING, SENT }
    @Id @Column(name = "event_id", nullable = false) private UUID eventId;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false, unique = true) private AnalysisJob job;
    @Column(nullable = false, columnDefinition = "TEXT") private String payload;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private Status status;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "attempt_count", nullable = false) private int attemptCount;
    @Column(name = "next_attempt_at", nullable = false) private Instant nextAttemptAt;
    @Column(name = "sent_at") private Instant sentAt;
    @Column(name = "last_error", length = 200) private String lastError;

    public AnalysisOutbox(AnalysisJob job, String payload) {
        this.eventId = UUID.randomUUID();
        this.job = job;
        this.payload = payload;
        this.status = Status.PENDING;
        this.createdAt = job.getRequestedAt();
        this.nextAttemptAt = this.createdAt;
    }

    public void markSent(Instant now) {
        attemptCount++;
        status = Status.SENT;
        sentAt = now;
        lastError = null;
    }

    public void recordFailure(Instant now, String errorCode) {
        attemptCount = Math.min(attemptCount + 1, 1_000_000);
        long delay = Math.min(300, 5L << Math.min(attemptCount - 1, 6));
        nextAttemptAt = now.plusSeconds(delay);
        lastError = errorCode; // Class name only: SDK messages may contain request data.
    }
}
