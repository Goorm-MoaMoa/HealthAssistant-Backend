package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisRequestedEvent;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisJob;
import MoaMoa.example.HealthAssistant.entity.record.WearableMetric;
import MoaMoa.example.HealthAssistant.entity.record.InbodyRecord;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.*;
import MoaMoa.example.HealthAssistant.service.analysis.AnalysisJobService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import java.time.LocalDate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql = false, properties = {"spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"})
@ContextConfiguration(classes = AnalysisJobIntegrationTest.Config.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AnalysisJobIntegrationTest {
    @Configuration
    @EntityScan("MoaMoa.example.HealthAssistant.entity")
    @EnableJpaRepositories("MoaMoa.example.HealthAssistant.repository")
    @Import({AnalysisJobService.class, MoaMoa.example.HealthAssistant.service.UserService.class})
    static class Config {
        @Bean java.time.Clock analysisClock() { return java.time.Clock.fixed(java.time.Instant.parse("2026-09-15T16:00:00Z"), java.time.ZoneId.of("Asia/Seoul")); }
        @Bean ObjectMapper objectMapper() { return new ObjectMapper().findAndRegisterModules(); }
    }
    @Autowired AnalysisJobService service;
    @Autowired MoaMoa.example.HealthAssistant.service.UserService userService;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient cognito;
    @Autowired UserRepository users;
    @Autowired WearableMetricRepository wearables;
    @Autowired InbodyRecordRepository inbodies;
    @Autowired AnalysisJobRepository jobs;
    @Autowired AnalysisOutboxRepository outbox;
    @MockitoSpyBean ObjectMapper mapper;

    @BeforeEach void clean() {
        reset(mapper);
        outbox.deleteAll(); jobs.deleteAll(); wearables.deleteAll(); inbodies.deleteAll(); users.deleteAll();
    }

    private User user(String email) {
        return users.saveAndFlush(User.builder().email(email).nickname("test")
                .birthDate(LocalDate.of(2000, 1, 1)).height(170.0).weight(60.0).healthGoal("test").build());
    }
    private void metric(User user) {
        wearables.saveAndFlush(WearableMetric.builder().user(user).recordDate(LocalDate.of(2026, 9, 16))
                .activeCalories(320).sleepDurationMinutes(380).avgHeartRate(72).build());
    }

    @Test void savesJobAndSnapshotWithoutInbodyOrEmail() throws Exception {
        var owner = user("owner@example.test"); metric(owner);
        var response = service.request(owner.getEmail(), "test-key");
        assertThat(response.status()).isEqualTo(AnalysisJob.Status.PENDING);
        assertThat(jobs.count()).isEqualTo(1);
        assertThat(outbox.count()).isEqualTo(1);
        var payload = mapper.readTree(outbox.findAll().getFirst().getPayload());
        assertThat(payload.get("jobId").asText()).isEqualTo(response.jobId().toString());
        assertThat(payload.get("userId").asText()).isEqualTo(owner.getUserId().toString());
        assertThat(payload.get("input").get("activeCalories").asInt()).isEqualTo(320);
        assertThat(payload.get("input").get("weight").isNull()).isTrue();
        assertThat(payload.toString()).doesNotContain(owner.getEmail());
        assertThat(service.get(owner.getEmail(), response.jobId()).jobId()).isEqualTo(response.jobId());
    }

    @Test void serializationFailureRollsBackAlreadyFlushedJob() throws Exception {
        var owner = user("owner@example.test"); metric(owner);
        doThrow(new JsonProcessingException("test") {}).when(mapper).writeValueAsString(any(AnalysisRequestedEvent.class));
        assertThatThrownBy(() -> service.request(owner.getEmail(), "test-key")).isInstanceOf(IllegalStateException.class);
        assertThat(jobs.count()).isZero();
        assertThat(outbox.count()).isZero();
    }

    @Test void latestInbodyIsSnapshottedAndLaterEditsDoNotChangeMessage() throws Exception {
        var owner = user("owner@example.test"); metric(owner);
        inbodies.saveAndFlush(InbodyRecord.builder().user(owner).measuredDate(LocalDate.of(2026, 9, 16).minusDays(2))
                .weight(60.0).bodyFatPercentage(20.0).skeletalMuscleMass(25.0).build());
        var latest = inbodies.saveAndFlush(InbodyRecord.builder().user(owner).measuredDate(LocalDate.of(2026, 9, 16).minusDays(1))
                .weight(61.0).bodyFatPercentage(21.0).skeletalMuscleMass(26.0).build());
        service.request(owner.getEmail(), "test-key");
        latest.setWeight(99.0); inbodies.saveAndFlush(latest);
        var payload = mapper.readTree(outbox.findAll().getFirst().getPayload());
        assertThat(payload.get("source").get("inbodyRecordId").asLong()).isEqualTo(latest.getInbodyRecordId());
        assertThat(payload.get("input").get("weight").asDouble()).isEqualTo(61.0);
    }

    @Test void missingWearableCreatesNothing() {
        var owner = user("owner@example.test");
        assertThatThrownBy(() -> service.request(owner.getEmail(), "test-key")).isInstanceOf(IllegalArgumentException.class);
        assertThat(jobs.count()).isZero(); assertThat(outbox.count()).isZero();
    }

    @Test void anotherUserCannotReadJob() {
        var owner = user("owner@example.test"); metric(owner);
        var other = user("other@example.test");
        var response = service.request(owner.getEmail(), "test-key");
        assertThatThrownBy(() -> service.get(other.getEmail(), response.jobId())).isInstanceOf(AccessDeniedException.class);
    }

    @Test void retryReturnsSameJobEvenAfterInputChanges() {
        var owner = user("owner@example.test"); metric(owner);
        var first = service.request(owner.getEmail(), "retry-key");
        wearables.deleteAll();
        var second = service.request(owner.getEmail(), "retry-key");
        assertThat(second.jobId()).isEqualTo(first.jobId());
        assertThat(first.targetDate()).isEqualTo(LocalDate.of(2026, 9, 16));
        assertThat(jobs.count()).isEqualTo(1); assertThat(outbox.count()).isEqualTo(1);
    }
    @Test void differentKeysCreateSeparateJobs() {
        var owner = user("owner@example.test"); metric(owner);
        var first = service.request(owner.getEmail(), "one");
        assertThat(service.request(owner.getEmail(), "two").jobId()).isNotEqualTo(first.jobId());
        assertThat(outbox.count()).isEqualTo(2);
    }
    @Test void invalidKeyCreatesNothing() {
        assertThatThrownBy(() -> service.request("owner@example.test", null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(jobs.count()).isZero(); assertThat(outbox.count()).isZero();
    }
    @Test void deletingUserRemovesTheirJobAndSnapshot() {
        var owner = user("owner@example.test"); metric(owner);
        service.request(owner.getEmail(), "delete-key");
        // Other existing domain records must be removed according to the existing deletion policy.
        wearables.deleteAll();
        userService.deleteUser(owner.getUserId());
        assertThat(users.findById(owner.getUserId())).isEmpty();
        assertThat(jobs.count()).isZero(); assertThat(outbox.count()).isZero();
    }

    @Test void failedUserDeletionRollsBackJobAndOutboxDeletion() {
        var owner = user("owner@example.test"); metric(owner);
        var job = service.request(owner.getEmail(), "rollback-delete-key");
        var before = outbox.findAll().getFirst();
        // Keep the real wearable FK so the user DELETE fails at transaction commit.
        assertThatThrownBy(() -> userService.deleteUser(owner.getUserId()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(users.findById(owner.getUserId())).isPresent();
        assertThat(jobs.findById(job.jobId())).isPresent();
        assertThat(outbox.findById(before.getEventId())).isPresent()
                .get().extracting(e -> e.getPayload()).isEqualTo(before.getPayload());
        assertThat(wearables.count()).isEqualTo(1);
    }

    @Test void concurrentRetriesCreateOneJob() throws Exception {
        var owner = user("owner@example.test"); metric(owner);
        var ready = new java.util.concurrent.CountDownLatch(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<java.util.UUID> submit = () -> {
                ready.countDown(); start.await();
                return service.request(owner.getEmail(), "concurrent-key").jobId();
            };
            var one = pool.submit(submit); var two = pool.submit(submit);
            assertThat(ready.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(one.get(10, java.util.concurrent.TimeUnit.SECONDS))
                    .isEqualTo(two.get(10, java.util.concurrent.TimeUnit.SECONDS));
        } finally { start.countDown(); }
        assertThat(jobs.count()).isEqualTo(1); assertThat(outbox.count()).isEqualTo(1);
    }
}
