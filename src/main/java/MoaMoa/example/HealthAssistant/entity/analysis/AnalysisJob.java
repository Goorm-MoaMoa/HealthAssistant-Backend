package MoaMoa.example.HealthAssistant.entity.analysis;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "analysis_jobs", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "request_key"}), indexes = @Index(name = "idx_analysis_job_user", columnList = "user_id,requested_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AnalysisJob {
    public enum Status { PENDING, PROCESSING, DONE, FAILED }
    @Id @Column(name = "job_id", nullable = false) private UUID jobId;
    @Column(name = "user_id", nullable = false) private UUID userId;
    @Column(name = "request_key", nullable = false, length = 128) private String requestKey;
    @Column(name = "target_date", nullable = false) private LocalDate targetDate;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private Status status;
    @Column(name = "requested_at", nullable = false) private Instant requestedAt;

    public AnalysisJob(UUID jobId, UUID userId, LocalDate targetDate, Instant requestedAt, String requestKey) {
        this.requestKey = requestKey;
        this.jobId = jobId;
        this.userId = userId;
        this.targetDate = targetDate;
        this.requestedAt = requestedAt;
        this.status = Status.PENDING;
    }
}
