package MoaMoa.example.HealthAssistant.repository;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisJob;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;
public interface AnalysisJobRepository extends JpaRepository<AnalysisJob, UUID> {
    Optional<AnalysisJob> findByUserIdAndRequestKey(UUID userId, String requestKey);
    java.util.List<AnalysisJob> findByUserIdAndTargetDateAndStatus(UUID userId, java.time.LocalDate date, AnalysisJob.Status status);
    void deleteByUserId(UUID userId);
    Optional<AnalysisJob> findByJobIdAndUserId(UUID jobId, UUID userId);
}
