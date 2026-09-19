package MoaMoa.example.HealthAssistant.service.analysis;

import MoaMoa.example.HealthAssistant.dto.analysis.*;
import MoaMoa.example.HealthAssistant.entity.analysis.*;
import MoaMoa.example.HealthAssistant.repository.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AnalysisJobService {
    private final UserRepository users;
    private final WearableMetricRepository wearables;
    private final InbodyRecordRepository inbodies;
    private final AnalysisJobRepository jobs;
    private final AnalysisOutboxRepository outbox;
    private final ObjectMapper objectMapper;
    private final java.time.Clock analysisClock;

    @Transactional
    public AnalysisJobResponse request(String email, String requestKey) {
        requireEmail(email);
        if (requestKey == null || !requestKey.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw new IllegalArgumentException("유효한 Idempotency-Key가 필요합니다 (1~128자).");
        }
        var user = users.lockByEmail(email).orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));
        // Serialize requests per user, including retries arriving on different API instances.
        var existing = jobs.findByUserIdAndRequestKey(user.getUserId(), requestKey);
        if (existing.isPresent()) return AnalysisJobResponse.from(existing.get());
        var date = LocalDate.now(analysisClock);
        var wearable = wearables.findByUserAndRecordDate(user, date)
                .orElseThrow(() -> new IllegalArgumentException("오늘 측정된 웨어러블 데이터가 없습니다. 먼저 동기화해 주세요."));
        var inbody = inbodies.findTopByUserOrderByMeasuredDateDesc(user).orElse(null);
        var job = jobs.saveAndFlush(new AnalysisJob(UUID.randomUUID(), user.getUserId(), date, analysisClock.instant(), requestKey));
        var event = new AnalysisRequestedEvent(1, job.getJobId(), "MANUAL_REQUEST", user.getUserId(), date,
                job.getRequestedAt(), new AnalysisRequestedEvent.Source(wearable.getMetricId(),
                inbody == null ? null : inbody.getInbodyRecordId()),
                new AnalysisRequestedEvent.Input(wearable.getActiveCalories(), wearable.getSleepDurationMinutes(),
                wearable.getAvgHeartRate(), inbody == null ? null : inbody.getWeight(),
                inbody == null ? null : inbody.getBodyFatPercentage(), inbody == null ? null : inbody.getSkeletalMuscleMass()));
        try {
            outbox.saveAndFlush(new AnalysisOutbox(job, objectMapper.writeValueAsString(event)));
        } catch (JsonProcessingException e) {
            // A runtime exception rolls back the job as well as the outbox transaction.
            throw new IllegalStateException("분석 요청 메시지를 생성하지 못했습니다.", e);
        }
        return AnalysisJobResponse.from(job);
    }

    @Transactional(readOnly = true)
    public AnalysisJobResponse get(String email, UUID jobId) {
        requireEmail(email);
        var user = users.findByEmail(email).orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));
        var job = jobs.findByJobIdAndUserId(jobId, user.getUserId())
                .orElseThrow(() -> new AccessDeniedException("분석 작업에 접근할 수 없습니다."));
        return AnalysisJobResponse.from(job);
    }

    private void requireEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("인증된 사용자 이메일이 필요합니다.");
        }
    }
}
