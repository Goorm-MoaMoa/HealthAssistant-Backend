package MoaMoa.example.HealthAssistant.dto.analysis;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Immutable input snapshot; no email or token is included in the message. */
public record AnalysisRequestedEvent(int schemaVersion, UUID jobId, String trigger, UUID userId,
        LocalDate targetDate, Instant requestedAt, Source source, Input input) {
    public record Source(UUID wearableRecordId, Long inbodyRecordId) {}
    public record Input(Integer activeCalories, Integer sleepDurationMinutes, Integer avgHeartRate,
                        Double weight, Double bodyFatPercentage, Double skeletalMuscleMass) {}
}
