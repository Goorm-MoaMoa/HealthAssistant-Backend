package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.dto.admin.CognitoMismatchReportDto;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisJob;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisOutbox;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisResult;
import MoaMoa.example.HealthAssistant.entity.analysis.CoachingMessage;
import MoaMoa.example.HealthAssistant.entity.analysis.FatigueRecord;
import MoaMoa.example.HealthAssistant.entity.board.Inquiry;
import MoaMoa.example.HealthAssistant.entity.board.InquiryComment;
import MoaMoa.example.HealthAssistant.entity.board.Notice;
import MoaMoa.example.HealthAssistant.entity.push.UserFcmToken;
import MoaMoa.example.HealthAssistant.entity.record.InbodyRecord;
import MoaMoa.example.HealthAssistant.entity.record.WearableMetric;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.exception.ConflictException;
import MoaMoa.example.HealthAssistant.repository.*;
import MoaMoa.example.HealthAssistant.service.UserAccountDeletionService;
import MoaMoa.example.HealthAssistant.service.UserService;
import MoaMoa.example.HealthAssistant.service.admin.AdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDisableUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminEnableUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminUserGlobalSignOutRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ListUsersRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ListUsersResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserStatusType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DataJpaTest(
        showSql = false,
        properties = {
                "app.cognito.user-pool-id=ap-northeast-2_testPool",
                "spring.jpa.hibernate.ddl-auto=create-drop",
                "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
                "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
        }
)
@ContextConfiguration(classes = UserAccountDeletionH2IntegrationTest.Config.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class UserAccountDeletionH2IntegrationTest {

    @Configuration
    @EnableJpaAuditing
    @EntityScan("MoaMoa.example.HealthAssistant.entity")
    @EnableJpaRepositories("MoaMoa.example.HealthAssistant.repository")
    @Import({UserAccountDeletionService.class, AdminService.class})
    static class Config {
        @Bean
        TransactionTemplate transactionTemplate(PlatformTransactionManager transactionManager) {
            return new TransactionTemplate(transactionManager);
        }
    }

    @Autowired UserAccountDeletionService deletionService;
    @Autowired AdminService adminService;
    @Autowired TransactionTemplate transactionTemplate;
    @MockitoBean CognitoIdentityProviderClient cognitoClient;

    @Autowired UserRepository users;
    @Autowired NoticeRepository notices;
    @Autowired InquiryRepository inquiries;
    @Autowired InquiryCommentRepository inquiryComments;
    @Autowired CoachingMessageRepository coachingMessages;
    @Autowired FatigueRecordRepository fatigueRecords;
    @Autowired AnalysisResultRepository analysisResults;
    @Autowired InbodyRecordRepository inbodyRecords;
    @Autowired WearableMetricRepository wearableMetrics;
    @Autowired UserFcmTokenRepository fcmTokens;
    @Autowired AnalysisOutboxRepository analysisOutboxes;
    @Autowired AnalysisJobRepository analysisJobs;

    @BeforeEach
    void cleanDatabase() {
        reset(cognitoClient);
        inquiryComments.deleteAll();
        inquiries.deleteAll();
        notices.deleteAll();
        coachingMessages.deleteAll();
        fatigueRecords.deleteAll();
        analysisResults.deleteAll();
        inbodyRecords.deleteAll();
        wearableMetrics.deleteAll();
        fcmTokens.deleteAll();
        analysisOutboxes.deleteAll();
        analysisJobs.deleteAll();
        users.deleteAll();
    }

    private User saveUser(UUID id, String email, String status, Set<String> roles, Set<String> permissions) {
        return users.saveAndFlush(User.builder()
                .userId(id)
                .email(email)
                .nickname("nick-" + email.split("@")[0])
                .birthDate(LocalDate.of(1992, 5, 10))
                .height(172.0)
                .weight(65.0)
                .healthGoal("HEALTH")
                .status(status)
                .roles(new java.util.HashSet<>(roles))
                .permissions(new java.util.HashSet<>(permissions))
                .build());
    }

    private void populateAllChildTablesForTarget(User target, User otherUser) {
        notices.saveAndFlush(Notice.builder()
                .title("점검 공지")
                .content("공지 내용")
                .author(target)
                .build());

        Inquiry targetInquiry = inquiries.saveAndFlush(Inquiry.builder()
                .title("대상자 본인 문의")
                .content("문의 내용")
                .author(target)
                .build());
        inquiryComments.saveAndFlush(InquiryComment.builder()
                .inquiry(targetInquiry)
                .admin(otherUser)
                .content("다른 관리자의 답변")
                .build());

        Inquiry otherInquiry = inquiries.saveAndFlush(Inquiry.builder()
                .title("일반 사용자 문의")
                .content("질문 내용")
                .author(otherUser)
                .build());
        inquiryComments.saveAndFlush(InquiryComment.builder()
                .inquiry(otherInquiry)
                .admin(target)
                .content("삭제 대상 관리자의 답변")
                .build());

        InbodyRecord inbody = inbodyRecords.saveAndFlush(InbodyRecord.builder()
                .user(target)
                .measuredDate(LocalDate.of(2026, 11, 10))
                .weight(65.0)
                .skeletalMuscleMass(30.0)
                .bodyFatPercentage(18.0)
                .build());

        WearableMetric wearable = wearableMetrics.saveAndFlush(WearableMetric.builder()
                .user(target)
                .recordDate(LocalDate.of(2026, 11, 10))
                .stepCount(8500)
                .activeCalories(320)
                .sleepDurationMinutes(420)
                .avgHeartRate(68)
                .syncedAt(LocalDateTime.of(2026, 11, 10, 8, 0))
                .build());

        AnalysisResult result = analysisResults.saveAndFlush(AnalysisResult.builder()
                .user(target)
                .inbodyRecord(inbody)
                .wearableMetric(wearable)
                .analysisDate(LocalDate.of(2026, 11, 10))
                .targetDate(LocalDate.of(2026, 11, 10))
                .fatigueScore(72)
                .fatigueLevel("LOW")
                .build());

        FatigueRecord fatigue = fatigueRecords.saveAndFlush(FatigueRecord.builder()
                .user(target)
                .analysisResult(result)
                .assessmentDate(LocalDate.of(2026, 11, 10))
                .totalScore(72)
                .riskGrade("LOW")
                .build());

        coachingMessages.saveAndFlush(CoachingMessage.builder()
                .user(target)
                .analysisResult(result)
                .fatigueRecord(fatigue)
                .category("SLEEP")
                .message("수면 패턴이 양호합니다.")
                .build());

        fcmTokens.saveAndFlush(UserFcmToken.builder()
                .user(target)
                .fcmToken("token-" + target.getUserId())
                .deviceType("ANDROID")
                .build());

        AnalysisJob job = analysisJobs.saveAndFlush(new AnalysisJob(
                UUID.randomUUID(),
                target.getUserId(),
                LocalDate.of(2026, 11, 10),
                Instant.now(),
                "req-key-1"
        ));
        analysisOutboxes.saveAndFlush(new AnalysisOutbox(job, "{}"));
    }

    @Test
    void hardDeleteByCaseInsensitiveEmailReassignsNoticesAndCommentsAndDeletesAllOwnedChildren() {
        User superAdmin = saveUser(UUID.randomUUID(), "root@admin.test", "ACTIVE", Set.of("SUPER_ADMIN"), Set.of());
        User targetAdmin = saveUser(UUID.randomUUID(), "LegacyAdmin@Admin.Test", "ACTIVE", Set.of("CS_ADMIN"), Set.of("INQUIRY_MANAGE"));
        User regularUser = saveUser(UUID.randomUUID(), "member@user.test", "ACTIVE", Set.of(), Set.of());

        populateAllChildTablesForTarget(targetAdmin, regularUser);

        Optional<UserAccountDeletionService.DeletionResult> deletedOpt =
                deletionService.deleteByIdentifierIfPresent("  legacyadmin@admin.test ");

        assertThat(deletedOpt).isPresent();
        UserAccountDeletionService.DeletionResult result = deletedOpt.get();
        assertThat(result.userId()).isEqualTo(targetAdmin.getUserId());
        assertThat(result.reassignedNotices()).isEqualTo(1L);
        assertThat(result.reassignedInquiryComments()).isEqualTo(1L);
        assertThat(result.reassignedToUserId()).isEqualTo(superAdmin.getUserId());

        assertThat(users.findById(targetAdmin.getUserId())).isEmpty();
        assertThat(users.findById(superAdmin.getUserId())).isPresent();
        assertThat(users.findById(regularUser.getUserId())).isPresent();

        assertThat(notices.findAll())
                .hasSize(1)
                .allSatisfy(n -> assertThat(n.getAuthor().getUserId()).isEqualTo(superAdmin.getUserId()));

        // 대상자의 inquiry 및 그 댓글은 삭제되고, 일반 사용자의 inquiry에 남긴 관리자 답변은 superAdmin에게 이관되어 보존됨
        assertThat(inquiries.findAll()).hasSize(1);
        assertThat(inquiryComments.findAll())
                .hasSize(1)
                .allSatisfy(c -> assertThat(c.getAdmin().getUserId()).isEqualTo(superAdmin.getUserId()));

        assertThat(coachingMessages.count()).isZero();
        assertThat(fatigueRecords.count()).isZero();
        assertThat(analysisResults.count()).isZero();
        assertThat(inbodyRecords.count()).isZero();
        assertThat(wearableMetrics.count()).isZero();
        assertThat(fcmTokens.count()).isZero();
        assertThat(analysisOutboxes.count()).isZero();
        assertThat(analysisJobs.count()).isZero();

        // 멱등 재호출 시 empty 반환
        assertThat(deletionService.deleteByIdentifierIfPresent(targetAdmin.getUserId().toString())).isEmpty();
    }

    @Test
    void hardDeleteByUuidWorksAndRejectsWithConflictAndRollsBackWhenNoActiveSuperAdminExists() {
        User targetAdmin = saveUser(UUID.randomUUID(), "orphan-admin@admin.test", "ACTIVE", Set.of("SUPER_ADMIN"), Set.of());
        User inactiveSuperAdmin = saveUser(UUID.randomUUID(), "inactive-super@admin.test", "INACTIVE", Set.of("SUPER_ADMIN"), Set.of());
        User normalUser = saveUser(UUID.randomUUID(), "user2@user.test", "ACTIVE", Set.of(), Set.of());

        populateAllChildTablesForTarget(targetAdmin, normalUser);

        assertThatThrownBy(() -> deletionService.deleteByIdentifierIfPresent(targetAdmin.getUserId().toString()))
                .isInstanceOf(ConflictException.class);

        // 트랜잭션 롤백 검증: targetInquiry 댓글, targetAdmin, notice 모두 그대로 유지되어야 함
        assertThat(users.findById(targetAdmin.getUserId())).isPresent();
        assertThat(notices.count()).isEqualTo(1L);
        assertThat(inquiries.count()).isEqualTo(2L);
        assertThat(inquiryComments.count()).isEqualTo(2L);
        assertThat(inactiveSuperAdmin.getStatus()).isEqualTo("INACTIVE");
    }

    @Test
    void deactivateByIdentifierMarksUserInactive() {
        User target = saveUser(UUID.randomUUID(), "disable@user.test", "ACTIVE", Set.of(), Set.of());

        boolean updated = deletionService.deactivateByIdentifierIfPresent(target.getUserId().toString());
        assertThat(updated).isTrue();
        assertThat(users.findById(target.getUserId())).get()
                .extracting(User::getStatus)
                .isEqualTo("INACTIVE");
        assertThat(deletionService.deactivateByIdentifierIfPresent("nonexistent@user.test")).isFalse();
    }

    @Test
    void cognitoMismatchReportDetectsMissingInCognitoUuidMismatchOnlyInCognitoAndRelatedCounts() {
        UUID syncedSub = UUID.randomUUID();
        UUID dbLegacyId = UUID.randomUUID();
        UUID cognitoRealSubForMismatch = UUID.randomUUID();
        UUID ghostDbId = UUID.randomUUID();
        UUID cognitoOnlySub = UUID.randomUUID();

        User synced = saveUser(syncedSub, "synced@admin.test", "ACTIVE", Set.of("SUPER_ADMIN"), Set.of());
        User mismatched = saveUser(dbLegacyId, "csmaster@admin.com", "ACTIVE", Set.of("CS_ADMIN"), Set.of());
        User ghost = saveUser(ghostDbId, "ghost@admin.com", "ACTIVE", Set.of("ADMIN"), Set.of());

        populateAllChildTablesForTarget(ghost, synced);
        notices.saveAndFlush(Notice.builder().title("CS 공지").content("내용").author(mismatched).build());

        UserType cognitoSynced = UserType.builder()
                .username("synced_user")
                .enabled(true)
                .userStatus(UserStatusType.CONFIRMED)
                .attributes(
                        AttributeType.builder().name("sub").value(syncedSub.toString()).build(),
                        AttributeType.builder().name("email").value("synced@admin.test").build()
                ).build();
        UserType cognitoMismatch = UserType.builder()
                .username("csmaster_user")
                .enabled(false)
                .userStatus(UserStatusType.CONFIRMED)
                .attributes(
                        AttributeType.builder().name("sub").value(cognitoRealSubForMismatch.toString()).build(),
                        AttributeType.builder().name("email").value("CSMASTER@admin.com").build()
                ).build();
        UserType cognitoOnly = UserType.builder()
                .username("mobile_only")
                .enabled(true)
                .userStatus(UserStatusType.UNCONFIRMED)
                .attributes(
                        AttributeType.builder().name("sub").value(cognitoOnlySub.toString()).build(),
                        AttributeType.builder().name("email").value("onlycognito@user.test").build()
                ).build();

        when(cognitoClient.listUsers(any(ListUsersRequest.class)))
                .thenReturn(ListUsersResponse.builder()
                        .users(cognitoSynced, cognitoMismatch)
                        .paginationToken("page-2")
                        .build())
                .thenReturn(ListUsersResponse.builder()
                        .users(cognitoOnly)
                        .build());

        CognitoMismatchReportDto report = adminService.getCognitoMismatchReport();

        assertThat(report.getTotalRdsUsers()).isEqualTo(3);
        assertThat(report.getTotalCognitoUsers()).isEqualTo(3);
        assertThat(report.getMissingInCognitoCount()).isEqualTo(1);
        assertThat(report.getUuidSubMismatchCount()).isEqualTo(1);
        assertThat(report.getOnlyInCognitoCount()).isEqualTo(1);
        assertThat(report.getRdsMismatches()).hasSize(2);

        CognitoMismatchReportDto.RdsMismatchItem mismatchItem = report.getRdsMismatches().stream()
                .filter(i -> "UUID_SUB_MISMATCH".equals(i.getMismatchType()))
                .findFirst().orElseThrow();
        assertThat(mismatchItem.getUserId()).isEqualTo(dbLegacyId);
        assertThat(mismatchItem.getCognitoSub()).isEqualTo(cognitoRealSubForMismatch.toString());
        assertThat(mismatchItem.getCognitoEnabled()).isFalse();
        assertThat(mismatchItem.getRelatedCounts().getNotices()).isEqualTo(1L);

        CognitoMismatchReportDto.RdsMismatchItem ghostItem = report.getRdsMismatches().stream()
                .filter(i -> "MISSING_IN_COGNITO".equals(i.getMismatchType()))
                .findFirst().orElseThrow();
        assertThat(ghostItem.getUserId()).isEqualTo(ghostDbId);
        assertThat(ghostItem.getRelatedCounts().getNotices()).isEqualTo(1L);
        assertThat(ghostItem.getRelatedCounts().getInquiries()).isEqualTo(1L);
        assertThat(ghostItem.getRelatedCounts().getInquiryComments()).isEqualTo(1L);
        assertThat(ghostItem.getRelatedCounts().getInbodyRecords()).isEqualTo(1L);
        assertThat(ghostItem.getRelatedCounts().getWearableMetrics()).isEqualTo(1L);
        assertThat(ghostItem.getRelatedCounts().getAnalysisResults()).isEqualTo(1L);
        assertThat(ghostItem.getRelatedCounts().getFatigueRecords()).isEqualTo(1L);
        assertThat(ghostItem.getRelatedCounts().getCoachingMessages()).isEqualTo(1L);

        assertThat(report.getOnlyInCognito())
                .singleElement()
                .satisfies(c -> assertThat(c.getCognitoSub()).isEqualTo(cognitoOnlySub.toString()));
    }

    @Test
    void adminDeleteUserBlocksSelfDeleteBySubOrEmail() {
        UUID legacyId = UUID.randomUUID();
        User root = saveUser(legacyId, "root@admin.test", "ACTIVE", Set.of("SUPER_ADMIN"), Set.of());

        assertThatThrownBy(() -> adminService.deleteUser(legacyId, legacyId.toString(), "other@admin.test"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("자기 자신");

        // legacy UUID와 JWT sub가 달라도 이메일이 일치하면 자기 삭제 차단
        assertThatThrownBy(() -> adminService.deleteUser(legacyId, UUID.randomUUID().toString(), "ROOT@admin.test"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("자기 자신");

        assertThat(users.findById(root.getUserId())).isPresent();
    }

    @Test
    void updateUserStatusSyncsCognitoDisableGlobalSignOutEnableAndPreventsSelfLockout() {
        User admin = saveUser(UUID.randomUUID(), "admin-op@admin.test", "ACTIVE", Set.of("SUPER_ADMIN"), Set.of());
        User target = saveUser(UUID.randomUUID(), "S1116@test.com", "ACTIVE", Set.of(), Set.of());

        // 1. 비활성화: Cognito AdminDisableUser + AdminUserGlobalSignOut 호출 및 RDS INACTIVE 반영
        adminService.updateUserStatus(target.getUserId(), "INACTIVE", admin.getUserId().toString(), admin.getEmail());

        ArgumentCaptor<AdminDisableUserRequest> disableCaptor = ArgumentCaptor.forClass(AdminDisableUserRequest.class);
        verify(cognitoClient).adminDisableUser(disableCaptor.capture());
        assertThat(disableCaptor.getValue().userPoolId()).isEqualTo("ap-northeast-2_testPool");
        assertThat(disableCaptor.getValue().username()).isEqualTo("S1116@test.com");

        ArgumentCaptor<AdminUserGlobalSignOutRequest> signOutCaptor = ArgumentCaptor.forClass(AdminUserGlobalSignOutRequest.class);
        verify(cognitoClient).adminUserGlobalSignOut(signOutCaptor.capture());
        assertThat(signOutCaptor.getValue().username()).isEqualTo("S1116@test.com");

        assertThat(users.findById(target.getUserId())).get()
                .extracting(User::getStatus)
                .isEqualTo("INACTIVE");

        // 2. 활성화 복구: Cognito AdminEnableUser 호출 및 RDS ACTIVE 반영
        adminService.updateUserStatus(target.getUserId(), "ACTIVE", admin.getUserId().toString(), admin.getEmail());

        ArgumentCaptor<AdminEnableUserRequest> enableCaptor = ArgumentCaptor.forClass(AdminEnableUserRequest.class);
        verify(cognitoClient).adminEnableUser(enableCaptor.capture());
        assertThat(enableCaptor.getValue().username()).isEqualTo("S1116@test.com");

        assertThat(users.findById(target.getUserId())).get()
                .extracting(User::getStatus)
                .isEqualTo("ACTIVE");

        // 3. 자기 자신 비활성화 차단 (sub 및 대소문자 무시 email 기준)
        reset(cognitoClient);
        assertThatThrownBy(() -> adminService.updateUserStatus(
                admin.getUserId(), "INACTIVE", admin.getUserId().toString(), "other@admin.test"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("자기 자신");
        assertThatThrownBy(() -> adminService.updateUserStatus(
                admin.getUserId(), "BANNED", UUID.randomUUID().toString(), "ADMIN-OP@admin.test"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("자기 자신");
        verifyNoInteractions(cognitoClient);
    }

    @Test
    void updateUserStatusHandlesMissingCognitoUserGlobalSignOutFailureAndCognitoOutage() {
        User admin = saveUser(UUID.randomUUID(), "admin2@admin.test", "ACTIVE", Set.of("SUPER_ADMIN"), Set.of());
        User ghostUser = saveUser(UUID.randomUUID(), "ghost-status@test.com", "ACTIVE", Set.of(), Set.of());
        User fallbackUser = saveUser(UUID.randomUUID(), "uuid-username@test.com", "ACTIVE", Set.of(), Set.of());

        // 1. email/UUID 모두 Cognito에 없는 유령 계정이라도 RDS 상태 변경은 정상 완료
        when(cognitoClient.adminDisableUser(any(AdminDisableUserRequest.class)))
                .thenThrow(UserNotFoundException.builder().message("User does not exist.").build());

        adminService.updateUserStatus(ghostUser.getUserId(), "INACTIVE", admin.getUserId().toString(), admin.getEmail());
        verify(cognitoClient, times(2)).adminDisableUser(any(AdminDisableUserRequest.class));
        assertThat(users.findById(ghostUser.getUserId())).get()
                .extracting(User::getStatus)
                .isEqualTo("INACTIVE");

        // 2. email 조회 실패 시 UUID로 재시도 성공, GlobalSignOut 실패 시에도 비활성화 유지
        reset(cognitoClient);
        when(cognitoClient.adminDisableUser(any(AdminDisableUserRequest.class)))
                .thenAnswer(inv -> {
                    AdminDisableUserRequest req = inv.getArgument(0);
                    if ("uuid-username@test.com".equals(req.username())) {
                        throw UserNotFoundException.builder().message("not found by email").build();
                    }
                    return null;
                });
        when(cognitoClient.adminUserGlobalSignOut(any(AdminUserGlobalSignOutRequest.class)))
                .thenThrow(new RuntimeException("signout failed"));

        adminService.updateUserStatus(fallbackUser.getUserId(), "BANNED", admin.getUserId().toString(), admin.getEmail());
        assertThat(users.findById(fallbackUser.getUserId())).get()
                .extracting(User::getStatus)
                .isEqualTo("BANNED");

        // 3. Cognito 장애(SdkClientException) 발생 시 예외 전파 및 DB 상태 롤백/유지
        reset(cognitoClient);
        doThrow(SdkClientException.create("Cognito timeout"))
                .when(cognitoClient).adminEnableUser(any(AdminEnableUserRequest.class));

        assertThatThrownBy(() -> adminService.updateUserStatus(
                fallbackUser.getUserId(), "ACTIVE", admin.getUserId().toString(), admin.getEmail()))
                .isInstanceOf(SdkClientException.class);
        assertThat(users.findById(fallbackUser.getUserId())).get()
                .extracting(User::getStatus)
                .isEqualTo("BANNED");
    }

    @Test
    void cognitoWebhookPreservesWithdrawnStatusAndUserServiceBlocksInactiveUser() {
        User withdrawn = saveUser(UUID.randomUUID(), "withdrawn@user.test", "WITHDRAWN", Set.of(), Set.of());
        User active = saveUser(UUID.randomUUID(), "active-user@user.test", "ACTIVE", Set.of(), Set.of());

        // WITHDRAWN 계정에 늦게 도착한 AdminDisableUser 웹훅은 상태를 INACTIVE로 덮어쓰지 않음
        assertThat(deletionService.deactivateByIdentifierIfPresent("withdrawn@user.test")).isTrue();
        assertThat(users.findById(withdrawn.getUserId())).get()
                .extracting(User::getStatus)
                .isEqualTo("WITHDRAWN");

        // AdminEnableUser 웹훅은 상태를 ACTIVE로 복구
        assertThat(deletionService.activateByIdentifierIfPresent("withdrawn@user.test")).isTrue();
        assertThat(users.findById(withdrawn.getUserId())).get()
                .extracting(User::getStatus)
                .isEqualTo("ACTIVE");

        // UserService.getUserByEmail은 비활성 계정을 AccessDeniedException으로 차단
        UserService userService = new UserService(users, cognitoClient, analysisJobs, analysisOutboxes, transactionTemplate);
        assertThat(userService.getUserByEmail("active-user@user.test").getStatus()).isEqualTo("ACTIVE");

        deletionService.deactivateByIdentifierIfPresent(active.getEmail());
        assertThatThrownBy(() -> userService.getUserByEmail("active-user@user.test"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("비활성화");
    }
}
