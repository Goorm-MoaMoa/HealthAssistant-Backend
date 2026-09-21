package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.dto.analysis.*;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisJob;
import MoaMoa.example.HealthAssistant.entity.record.WearableMetric;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.*;
import MoaMoa.example.HealthAssistant.service.analysis.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.*;
import org.springframework.transaction.annotation.*;
import java.time.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql=false, properties={"spring.jpa.hibernate.ddl-auto=create-drop",
 "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect", "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"})
@ContextConfiguration(classes=AnalysisWorkerIntegrationTest.Config.class)
@Transactional(propagation=Propagation.NOT_SUPPORTED)
class AnalysisWorkerIntegrationTest {
 @Configuration @EntityScan("MoaMoa.example.HealthAssistant.entity")
 @EnableJpaRepositories("MoaMoa.example.HealthAssistant.repository")
 @Import({AnalysisWorkerService.class,AnalysisJobService.class,AnalysisService.class,CoachingService.class})
 static class Config {
  @Bean Clock analysisClock() { return mock(Clock.class); }
  @Bean ObjectMapper objectMapper() { return new ObjectMapper().findAndRegisterModules(); }
 }
 @MockitoBean MoaMoa.example.HealthAssistant.client.AnalysisClient client;
 @MockitoBean MoaMoa.example.HealthAssistant.service.push.PushService push;
 @MockitoSpyBean CoachingService coaching;
 @Autowired AnalysisWorkerService worker;
 @Autowired AnalysisJobService requests;
 @Autowired UserRepository users;
 @Autowired WearableMetricRepository wearables;
 @Autowired AnalysisJobRepository jobs;
 @Autowired AnalysisOutboxRepository outbox;
 @Autowired AnalysisResultRepository results;
 @Autowired CoachingMessageRepository messages;
 @Autowired Clock clock;
 User user;
 Instant now=Instant.parse("2026-09-21T10:00:00Z");
 @BeforeEach void setup() {
  reset(coaching); when(clock.instant()).thenReturn(now); when(clock.getZone()).thenReturn(ZoneId.of("Asia/Seoul"));
  messages.deleteAll(); results.deleteAll(); outbox.deleteAll(); jobs.deleteAll(); wearables.deleteAll(); users.deleteAll();
  user=users.saveAndFlush(User.builder().email("worker@example.test").nickname("test")
   .birthDate(LocalDate.of(2000,1,1)).height(170.0).weight(60.0).healthGoal("test").build());
  wearables.saveAndFlush(WearableMetric.builder().user(user).recordDate(LocalDate.of(2026,9,21))
   .activeCalories(320).sleepDurationMinutes(380).avgHeartRate(72).build());
 }
 AnalysisResponseDto result(int score) {
  return AnalysisResponseDto.builder().fatigueScore(score).sleepStatus("FAIR").activityStatus("GOOD")
   .heartRateStatus("NORMAL").bodyStatus("UNKNOWN").fatigueLevel("MODERATE")
   .mainFactors("sleep").analysisSummary("summary").recommendationSummary("rest").build();
 }
 @Test void duplicateCompletionStoresOneResultAndCoaching() {
  var id=requests.request(user.getEmail(),"one").jobId(); var claim=worker.claim(id);
  assertThat(claim.outcome()).isEqualTo("CLAIMED");
  assertThat(worker.claim(id).outcome()).isEqualTo("BUSY");
  assertThat(worker.complete(id,claim.leaseToken(),result(40))).isEqualTo("DONE");
  assertThat(worker.complete(id,claim.leaseToken(),result(70))).isEqualTo("DONE");
  assertThat(worker.claim(id).outcome()).isEqualTo("DONE");
  assertThat(results.count()).isEqualTo(1); assertThat(messages.count()).isEqualTo(1);
  assertThat(results.findAll().getFirst().getFatigueScore()).isEqualTo(40);
  assertThat(jobs.findById(id).orElseThrow().getResultPayload()).contains("40");
  verifyNoInteractions(push);
 }
 @Test void expiredLeaseCanBeReclaimedAndOldWorkerCannotCommit() {
  var id=requests.request(user.getEmail(),"one").jobId(); var first=worker.claim(id);
  when(clock.instant()).thenReturn(now.plusSeconds(121));
  var second=worker.claim(id); assertThat(second.outcome()).isEqualTo("CLAIMED");
  assertThat(worker.complete(id,first.leaseToken(),result(80))).isEqualTo("STALE");
  assertThat(results.count()).isZero();
  assertThat(worker.complete(id,second.leaseToken(),result(30))).isEqualTo("DONE");
 }
 @Test void coachingFailureRollsBackResultAndDone() {
  var id=requests.request(user.getEmail(),"one").jobId(); var claim=worker.claim(id);
  doThrow(new IllegalStateException("test failure")).when(coaching).createWorkerCoachingMessage(any(),any());
  assertThatThrownBy(()->worker.complete(id,claim.leaseToken(),result(40))).isInstanceOf(IllegalStateException.class);
  assertThat(results.count()).isZero(); assertThat(messages.count()).isZero();
  assertThat(jobs.findById(id).orElseThrow().getStatus()).isEqualTo(AnalysisJob.Status.PROCESSING);
  reset(coaching);
  assertThat(worker.complete(id,claim.leaseToken(),result(40))).isEqualTo("DONE");
 }
 @Test void lateOlderResultCannotOverwriteNewerDailyResult() {
  var old=requests.request(user.getEmail(),"old").jobId(); var first=worker.claim(old);
  when(clock.instant()).thenReturn(now.plusSeconds(1));
  var fresh=requests.request(user.getEmail(),"new").jobId(); var second=worker.claim(fresh);
  worker.complete(fresh,second.leaseToken(),result(20)); worker.complete(old,first.leaseToken(),result(80));
  assertThat(results.count()).isEqualTo(1); assertThat(messages.count()).isEqualTo(1);
  assertThat(results.findAll().getFirst().getFatigueScore()).isEqualTo(20);
  assertThat(jobs.findById(old).orElseThrow().getResultPayload()).contains("80");
 }
 @Test void invalidResultCannotFinishJob() {
  var id=requests.request(user.getEmail(),"one").jobId(); var claim=worker.claim(id);
  assertThatThrownBy(()->worker.complete(id,claim.leaseToken(),result(101))).isInstanceOf(IllegalArgumentException.class);
  assertThat(results.count()).isZero();
 }
 @Test void simultaneousClaimsHaveOneOwner() throws Exception {
  var id=requests.request(user.getEmail(),"one").jobId();
  try (var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
   var start=new java.util.concurrent.CountDownLatch(1);
   var a=pool.submit(()->{start.await(); return worker.claim(id).outcome();});
   var b=pool.submit(()->{start.await(); return worker.claim(id).outcome();});
   start.countDown();
   assertThat(java.util.List.of(a.get(10,java.util.concurrent.TimeUnit.SECONDS), b.get(10,java.util.concurrent.TimeUnit.SECONDS)))
    .containsExactlyInAnyOrder("CLAIMED","BUSY");
  }
 }
 @Test void simultaneousCompletionsStoreOnce() throws Exception {
  var id=requests.request(user.getEmail(),"one").jobId(); var claim=worker.claim(id);
  try (var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
   var start=new java.util.concurrent.CountDownLatch(1);
   var a=pool.submit(()->{start.await(); return worker.complete(id,claim.leaseToken(),result(40));});
   var b=pool.submit(()->{start.await(); return worker.complete(id,claim.leaseToken(),result(40));});
   start.countDown();
   assertThat(a.get(10,java.util.concurrent.TimeUnit.SECONDS)).isEqualTo("DONE");
   assertThat(b.get(10,java.util.concurrent.TimeUnit.SECONDS)).isEqualTo("DONE");
   assertThat(results.count()).isEqualTo(1); assertThat(messages.count()).isEqualTo(1);
  }
 }
 @Test void missingJobIsDiscardedWithoutAnalysis() {
  assertThat(worker.claim(java.util.UUID.randomUUID()).outcome()).isEqualTo("GONE");
 }
}
