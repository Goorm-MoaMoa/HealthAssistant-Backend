package MoaMoa.example.HealthAssistant.dto.analysis;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisJob;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
public record AnalysisJobResponse(UUID jobId, AnalysisJob.Status status, LocalDate targetDate, Instant requestedAt) {
    public static AnalysisJobResponse from(AnalysisJob job) {
        return new AnalysisJobResponse(job.getJobId(), job.getStatus(), job.getTargetDate(), job.getRequestedAt());
    }
}
