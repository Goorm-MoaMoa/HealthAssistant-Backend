package MoaMoa.example.HealthAssistant.repository;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisOutbox;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface AnalysisOutboxRepository extends JpaRepository<AnalysisOutbox, UUID> {
    java.util.Optional<AnalysisOutbox> findByJob_JobId(UUID jobId);
    void deleteByJob_UserId(UUID userId);

    @org.springframework.data.jpa.repository.Query(value = """
        SELECT * FROM analysis_outbox
        WHERE status = 'PENDING' AND next_attempt_at <= :now
        ORDER BY next_attempt_at, created_at, event_id
        LIMIT 1 FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    java.util.Optional<AnalysisOutbox> lockNextReady(
            @org.springframework.data.repository.query.Param("now") java.time.Instant now);
}
