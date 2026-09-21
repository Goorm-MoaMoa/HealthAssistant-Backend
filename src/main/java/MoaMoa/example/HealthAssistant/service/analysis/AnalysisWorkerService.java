package MoaMoa.example.HealthAssistant.service.analysis;

import MoaMoa.example.HealthAssistant.dto.analysis.*;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisJob;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AnalysisWorkerService {
    private final UserRepository users;
    private final AnalysisJobRepository jobs;
    private final AnalysisOutboxRepository outbox;
    private final WearableMetricRepository wearables;
    private final InbodyRecordRepository inbodies;
    private final AnalysisService analysis;
    private final CoachingService coaching;
    private final ObjectMapper mapper;
    private final Clock analysisClock;

    public record Claim(String outcome, UUID leaseToken, AnalysisRequestedEvent event) {}
    private record Locked(User user, AnalysisJob job) {}

    // Same lock order as request and account deletion: user first, then job.
    private Locked lock(UUID id) {
        var initial = jobs.findById(id).orElse(null);
        if (initial == null) return null;
        var user = users.lockById(initial.getUserId()).orElse(null);
        if (user == null) return null;
        // Refresh after waiting for the user lock; another transaction may have completed/deleted it.
        entityManager.clear();
        var job = jobs.findById(id).orElse(null);
        return job == null ? null : new Locked(users.findById(initial.getUserId()).orElseThrow(), job);
    }

    private final jakarta.persistence.EntityManager entityManager;

    @Transactional
    public Claim claim(UUID id) {
        var locked = lock(id);
        if (locked == null) return new Claim("GONE", null, null);
        var job = locked.job();
        if (job.getStatus() == AnalysisJob.Status.DONE) return new Claim("DONE", null, null);
        if (job.isBusy(analysisClock.instant())) return new Claim("BUSY", null, null);
        var event = event(id);
        var token = UUID.randomUUID();
        job.claim(token, analysisClock.instant().plusSeconds(120));
        return new Claim("CLAIMED", token, event);
    }

    @Transactional
    public String complete(UUID id, UUID token, AnalysisResponseDto result) {
        var locked = lock(id);
        if (locked == null) return "GONE";
        var job = locked.job();
        if (job.getStatus() == AnalysisJob.Status.DONE) return "DONE";
        if (!job.ownsLease(token, analysisClock.instant())) return "STALE";
        validate(result);
        var event = event(id);
        String payload;
        try { payload = mapper.writeValueAsString(result); }
        catch (Exception e) { throw new IllegalStateException("Cannot encode analysis result"); }

        // Preserve every job's result, but never let an older request overwrite a newer completed daily result.
        boolean newerDone = jobs.findByUserIdAndTargetDateAndStatus(job.getUserId(), job.getTargetDate(), AnalysisJob.Status.DONE)
                .stream().anyMatch(other -> other.getRequestedAt().isAfter(job.getRequestedAt())
                        || (other.getRequestedAt().equals(job.getRequestedAt())
                        && other.getJobId().toString().compareTo(job.getJobId().toString()) > 0));
        if (!newerDone) {
            var metric = wearables.findById(event.source().wearableRecordId()).orElse(null);
            var inbody = event.source().inbodyRecordId() == null ? null
                    : inbodies.findById(event.source().inbodyRecordId()).orElse(null);
            var saved = analysis.saveOrUpdateAnalysisResult(locked.user(), job.getTargetDate(), metric, inbody, result);
            saved.setAnalysisDate(java.time.LocalDate.now(analysisClock));
            coaching.createWorkerCoachingMessage(locked.user(), saved);
        }
        job.complete(payload, analysisClock.instant());
        return "DONE";
    }

    private AnalysisRequestedEvent event(UUID id) {
        try {
            return mapper.readValue(outbox.findByJob_JobId(id).orElseThrow().getPayload(), AnalysisRequestedEvent.class);
        } catch (Exception e) { throw new IllegalStateException("Missing or invalid stored analysis input"); }
    }

    private void validate(AnalysisResponseDto r) {
        if (r == null || r.getFatigueScore() == null || r.getFatigueScore() < 0 || r.getFatigueScore() > 100)
            throw new IllegalArgumentException("Invalid fatigue score");
        for (var value : new String[]{r.getSleepStatus(), r.getActivityStatus(), r.getHeartRateStatus(), r.getBodyStatus(), r.getFatigueLevel()})
            if (value == null || value.isBlank() || value.length() > 20) throw new IllegalArgumentException("Invalid result status");
        for (var value : new String[]{r.getMainFactors(), r.getAnalysisSummary(), r.getRecommendationSummary()})
            if (value == null || value.length() > 10000) throw new IllegalArgumentException("Invalid result summary");
    }
}
