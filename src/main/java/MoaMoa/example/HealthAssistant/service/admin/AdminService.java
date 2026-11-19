package MoaMoa.example.HealthAssistant.service.admin;

import MoaMoa.example.HealthAssistant.dto.admin.AdminCreateRequestDto;
import MoaMoa.example.HealthAssistant.dto.admin.AdminStatisticsDto;
import MoaMoa.example.HealthAssistant.dto.admin.AdminUserDto;
import MoaMoa.example.HealthAssistant.dto.admin.CognitoMismatchReportDto;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.*;
import MoaMoa.example.HealthAssistant.service.UserAccountDeletionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.*;

import java.time.LocalDate;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final AnalysisResultRepository analysisResultRepository;
    private final CoachingMessageRepository coachingMessageRepository;
    private final NoticeRepository noticeRepository;
    private final InquiryRepository inquiryRepository;
    private final InquiryCommentRepository inquiryCommentRepository;
    private final InbodyRecordRepository inbodyRecordRepository;
    private final WearableMetricRepository wearableMetricRepository;
    private final FatigueRecordRepository fatigueRecordRepository;
    private final UserAccountDeletionService userAccountDeletionService;
    private final CognitoIdentityProviderClient cognitoClient;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.cognito.user-pool-id}")
    private String userPoolId;

    /**
     * 관리자 계정 생성 (최고관리자 전용) — Cognito 외부 호출은 트랜잭션 밖에서 실행
     */
    public AdminUserDto createAdminUser(AdminCreateRequestDto dto) {
        // 1. AWS Cognito에 강제 회원 생성 (임시 비밀번호가 아닌 영구 비밀번호로 즉시 세팅)
        String cognitoSub = null;
        try {
            AdminCreateUserRequest createReq = AdminCreateUserRequest.builder()
                    .userPoolId(userPoolId)
                    .username(dto.getEmail())
                    .userAttributes(
                            AttributeType.builder().name("email").value(dto.getEmail()).build(),
                            AttributeType.builder().name("email_verified").value("true").build()
                    )
                    .temporaryPassword(dto.getPassword())
                    .messageAction(MessageActionType.SUPPRESS) // 이메일 발송 억제
                    .build();
            AdminCreateUserResponse createResp = cognitoClient.adminCreateUser(createReq);

            if (createResp.user() != null && createResp.user().attributes() != null) {
                cognitoSub = createResp.user().attributes().stream()
                        .filter(attr -> "sub".equalsIgnoreCase(attr.name()))
                        .map(AttributeType::value)
                        .findFirst()
                        .orElse(null);
            }

            // 바로 영구 비밀번호로 확정 (비밀번호 변경 없이 바로 사용 가능하도록)
            AdminSetUserPasswordRequest setPwReq = AdminSetUserPasswordRequest.builder()
                    .userPoolId(userPoolId)
                    .username(dto.getEmail())
                    .password(dto.getPassword())
                    .permanent(true)
                    .build();
            cognitoClient.adminSetUserPassword(setPwReq);

            // 권한 그룹(Admin)에 추가
            AdminAddUserToGroupRequest groupReq = AdminAddUserToGroupRequest.builder()
                    .userPoolId(userPoolId)
                    .username(dto.getEmail())
                    .groupName("Admin")
                    .build();
            cognitoClient.adminAddUserToGroup(groupReq);

        } catch (software.amazon.awssdk.core.exception.SdkException e) {
            // Cognito SDK 장애(타임아웃/5xx/인증요청 오류)는 GlobalExceptionHandler에서 HTTP 503/400으로 격리 응답
            throw e;
        }

        // 2. 자체 DB에 유저 정보 저장 (비밀번호 제외, Cognito sub를 user_id로 사용)
        User user = User.builder()
                .userId(cognitoSub != null ? UUID.fromString(cognitoSub) : null)
                .email(dto.getEmail())
                .nickname(dto.getName())
                // 관리자는 기본 키/몸무게/생일 등이 불필요하므로 더미값 지정 (또는 nullable 처리 필요)
                .birthDate(LocalDate.of(1990, 1, 1))
                .height(170.0)
                .weight(60.0)
                .healthGoal("ADMIN")
                .build();

        if (dto.getRoles() != null && !dto.getRoles().isEmpty()) {
            user.getRoles().addAll(dto.getRoles());
        }
        if (dto.getPermissions() != null && !dto.getPermissions().isEmpty()) {
            user.getPermissions().addAll(dto.getPermissions());
        }

        User savedUser = transactionTemplate.execute(status -> userRepository.save(user));
        return toDto(savedUser);
    }

    /**
     * 전체 유저 목록 페이징 조회
     */
    @Transactional(readOnly = true)
    public Page<AdminUserDto> getAllUsers(Pageable pageable) {
        return userRepository.findAll(pageable).map(this::toDto);
    }

    /**
     * 특정 유저 상세 조회
     */
    @Transactional(readOnly = true)
    public AdminUserDto getUserDetail(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId));
        return toDto(user);
    }

    /**
     * 유저 상태 변경 (하위 호환 오버로드)
     */
    public void updateUserStatus(UUID userId, String newStatus) {
        updateUserStatus(userId, newStatus, null, null);
    }

    /**
     * 유저 상태 변경 (예: ACTIVE -> INACTIVE / BANNED / WITHDRAWN) — Cognito 활성/비활성 동기화 포함.
     * 외부 Cognito API 호출은 DB 커넥션 풀 보호를 위해 트랜잭션 밖에서 실행합니다.
     */
    public void updateUserStatus(UUID userId, String newStatus, String operatorSub, String operatorEmail) {
        String normalizedStatus = newStatus != null && !newStatus.isBlank()
                ? newStatus.trim().toUpperCase(Locale.ROOT)
                : "ACTIVE";
        boolean isActiveTarget = "ACTIVE".equals(normalizedStatus);

        // 1. 짧은 읽기 트랜잭션으로 대상 유저 조회
        User targetUser = transactionTemplate.execute(status ->
                userRepository.findById(userId)
                        .orElseThrow(() -> new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId))
        );

        // 자기 자신 비활성화(Self-Lockout) 차단
        if (!isActiveTarget) {
            if (operatorSub != null && !operatorSub.isBlank() && operatorSub.equalsIgnoreCase(userId.toString())) {
                throw new IllegalArgumentException("자기 자신의 계정은 비활성화할 수 없습니다.");
            }
            if (operatorEmail != null && !operatorEmail.isBlank() && targetUser.getEmail() != null
                    && targetUser.getEmail().equalsIgnoreCase(operatorEmail.trim())) {
                throw new IllegalArgumentException("자기 자신의 계정은 비활성화할 수 없습니다.");
            }
        }

        // 2. 트랜잭션 외부에서 AWS Cognito 상태 동기화
        if (isActiveTarget) {
            syncCognitoUserEnable(targetUser);
        } else {
            syncCognitoUserDisable(targetUser);
        }

        // 3. 짧은 쓰기 트랜잭션으로 RDS 상태 반영
        transactionTemplate.executeWithoutResult(status -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId));
            user.setStatus(normalizedStatus);
            userRepository.save(user);
        });
        log.info("관리자가 유저 {} 의 상태를 {} 로 변경했습니다.", userId, normalizedStatus);
    }

    private void syncCognitoUserDisable(User user) {
        String resolvedUsername = executeCognitoWithIdentifierFallback(user, username ->
                cognitoClient.adminDisableUser(AdminDisableUserRequest.builder()
                        .userPoolId(userPoolId)
                        .username(username)
                        .build()),
                "비활성화");

        if (resolvedUsername == null) {
            return;
        }

        try {
            cognitoClient.adminUserGlobalSignOut(AdminUserGlobalSignOutRequest.builder()
                    .userPoolId(userPoolId)
                    .username(resolvedUsername)
                    .build());
            log.info("Cognito 유저 글로벌 세션 로그아웃 완료: username={}", resolvedUsername);
        } catch (Exception e) {
            // 부가 세션 만료 실패가 계정 비활성화 자체를 실패시키지 않도록 경고 로그만 기록
            log.warn("Cognito 글로벌 세션 로그아웃 중 오류(무시됨): username={}, error={}",
                    resolvedUsername, e.getMessage());
        }
    }

    private void syncCognitoUserEnable(User user) {
        executeCognitoWithIdentifierFallback(user, username ->
                cognitoClient.adminEnableUser(AdminEnableUserRequest.builder()
                        .userPoolId(userPoolId)
                        .username(username)
                        .build()),
                "활성화");
    }

    private String executeCognitoWithIdentifierFallback(
            User user,
            java.util.function.Consumer<String> cognitoAction,
            String actionLabel) {
        List<String> candidates = new ArrayList<>(2);
        if (user.getEmail() != null && !user.getEmail().isBlank()) {
            candidates.add(user.getEmail().trim());
        }
        String uuidStr = user.getUserId().toString();
        if (candidates.stream().noneMatch(c -> c.equalsIgnoreCase(uuidStr))) {
            candidates.add(uuidStr);
        }

        for (String candidate : candidates) {
            try {
                cognitoAction.accept(candidate);
                log.info("Cognito 유저 {} 동기화 완료: username={}", actionLabel, candidate);
                return candidate;
            } catch (UserNotFoundException ignored) {
                // 다음 식별자(UUID)로 재시도
            }
        }

        log.warn("Cognito에 사용자가 존재하지 않아 {} 동기화를 건너뜁니다. userId={}, email={}",
                actionLabel, user.getUserId(), user.getEmail());
        return null;
    }

    /**
     * 유저의 역할 변경 (SUPER_ADMIN 전용)
     */
    @Transactional
    public void updateUserRoles(UUID userId, java.util.Set<String> newRoles) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId));
        
        user.getRoles().clear();
        user.getRoles().addAll(newRoles);
        log.info("관리자가 유저 {} 의 역할(Role)을 {} 로 변경했습니다.", userId, newRoles);
    }

    /**
     * 유저의 세부 메뉴 권한 변경 (SUPER_ADMIN 전용)
     */
    @Transactional
    public void updateUserPermissions(UUID userId, java.util.Set<String> newPermissions) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId));
        
        user.getPermissions().clear();
        if (newPermissions != null) {
            user.getPermissions().addAll(newPermissions);
        }
        log.info("관리자가 유저 {} 의 세부 메뉴 권한(Permission)을 {} 로 변경했습니다.", userId, newPermissions);
    }

    /**
     * 관리자 대시보드 통계 조회
     */
    @Transactional(readOnly = true)
    public AdminStatisticsDto getStatistics() {
        long totalUsers = userRepository.count();
        long activeUsers = userRepository.countByStatus("ACTIVE");

        long totalAdmins = userRepository.countAdmins();
        long activeAdmins = userRepository.countAdminsByStatus("ACTIVE");

        long totalNormalUsers = totalUsers - totalAdmins;
        long activeNormalUsers = activeUsers - activeAdmins;

        long totalAnalysisResults = analysisResultRepository.count();
        long todayAnalysisResults = analysisResultRepository.countByTargetDate(LocalDate.now());
        long totalCoachingMessages = coachingMessageRepository.count();

        return AdminStatisticsDto.builder()
                .totalUsers(totalUsers)
                .activeUsers(activeUsers)
                .totalNormalUsers(totalNormalUsers)
                .activeNormalUsers(activeNormalUsers)
                .totalAdmins(totalAdmins)
                .activeAdmins(activeAdmins)
                .totalAnalysisResults(totalAnalysisResults)
                .todayAnalysisResults(todayAnalysisResults)
                .totalCoachingMessages(totalCoachingMessages)
                .build();
    }

    /**
     * RDS users 테이블과 AWS Cognito User Pool 간 계정 정합성 불일치를 감사(읽기 전용)합니다.
     * 외부 Cognito API 페이징 조회는 DB 트랜잭션 밖에서 실행합니다.
     */
    public CognitoMismatchReportDto getCognitoMismatchReport() {
        List<CognitoUserSnapshot> cognitoUsers = fetchAllCognitoUsers();

        RdsAuditSnapshot rdsSnapshot = transactionTemplate.execute(status -> new RdsAuditSnapshot(
                    userRepository.findAll().stream()
                            .map(u -> new RdsUserSnapshot(
                                    u.getUserId(),
                                    u.getEmail(),
                                    u.getNickname(),
                                    u.getStatus(),
                                    new TreeSet<>(u.getRoles() != null ? u.getRoles() : Collections.emptySet())
                            ))
                            .toList(),
                    toCountMap(noticeRepository.countGroupedByAuthorId()),
                    toCountMap(inquiryRepository.countGroupedByAuthorId()),
                    toCountMap(inquiryCommentRepository.countGroupedByAdminId()),
                    toCountMap(inbodyRecordRepository.countGroupedByUserId()),
                    toCountMap(wearableMetricRepository.countGroupedByUserId()),
                    toCountMap(analysisResultRepository.countGroupedByUserId()),
                    toCountMap(fatigueRecordRepository.countGroupedByUserId()),
                    toCountMap(coachingMessageRepository.countGroupedByUserId())
        ));

        Map<String, CognitoUserSnapshot> cognitoBySub = new HashMap<>();
        Map<String, CognitoUserSnapshot> cognitoByEmailLower = new HashMap<>();
        for (CognitoUserSnapshot cUser : cognitoUsers) {
            if (cUser.sub() != null && !cUser.sub().isBlank()) {
                cognitoBySub.put(cUser.sub(), cUser);
            }
            if (cUser.email() != null && !cUser.email().isBlank()) {
                cognitoByEmailLower.putIfAbsent(cUser.email().trim().toLowerCase(Locale.ROOT), cUser);
            }
        }

        Set<CognitoUserSnapshot> matchedCognito = Collections.newSetFromMap(new IdentityHashMap<>());
        List<CognitoMismatchReportDto.RdsMismatchItem> rdsMismatches = new ArrayList<>();
        int missingInCognitoCount = 0;
        int uuidSubMismatchCount = 0;

        for (RdsUserSnapshot rdsUser : rdsSnapshot.users()) {
            String rdsSub = rdsUser.userId().toString();
            String emailLower = rdsUser.email() != null ? rdsUser.email().trim().toLowerCase(Locale.ROOT) : "";

            CognitoUserSnapshot bySub = cognitoBySub.get(rdsSub);
            if (bySub != null) {
                matchedCognito.add(bySub);
                continue;
            }

            CognitoUserSnapshot byEmail = emailLower.isEmpty() ? null : cognitoByEmailLower.get(emailLower);
            CognitoMismatchReportDto.RelatedRecordCounts counts = buildRelatedCounts(rdsSnapshot, rdsUser.userId());

            if (byEmail != null) {
                matchedCognito.add(byEmail);
                uuidSubMismatchCount++;
                rdsMismatches.add(CognitoMismatchReportDto.RdsMismatchItem.builder()
                        .userId(rdsUser.userId())
                        .email(rdsUser.email())
                        .nickname(rdsUser.nickname())
                        .status(rdsUser.status())
                        .roles(rdsUser.roles())
                        .mismatchType("UUID_SUB_MISMATCH")
                        .cognitoSub(byEmail.sub())
                        .cognitoUsername(byEmail.username())
                        .cognitoEnabled(byEmail.enabled())
                        .cognitoStatus(byEmail.status())
                        .relatedCounts(counts)
                        .build());
            } else {
                missingInCognitoCount++;
                rdsMismatches.add(CognitoMismatchReportDto.RdsMismatchItem.builder()
                        .userId(rdsUser.userId())
                        .email(rdsUser.email())
                        .nickname(rdsUser.nickname())
                        .status(rdsUser.status())
                        .roles(rdsUser.roles())
                        .mismatchType("MISSING_IN_COGNITO")
                        .relatedCounts(counts)
                        .build());
            }
        }

        List<CognitoMismatchReportDto.CognitoOnlyItem> onlyInCognito = cognitoUsers.stream()
                .filter(c -> !matchedCognito.contains(c))
                .map(c -> CognitoMismatchReportDto.CognitoOnlyItem.builder()
                        .cognitoSub(c.sub())
                        .cognitoUsername(c.username())
                        .email(c.email())
                        .enabled(c.enabled())
                        .cognitoStatus(c.status())
                        .build())
                .toList();

        return CognitoMismatchReportDto.builder()
                .totalRdsUsers(rdsSnapshot.users().size())
                .totalCognitoUsers(cognitoUsers.size())
                .missingInCognitoCount(missingInCognitoCount)
                .uuidSubMismatchCount(uuidSubMismatchCount)
                .onlyInCognitoCount(onlyInCognito.size())
                .rdsMismatches(rdsMismatches)
                .onlyInCognito(onlyInCognito)
                .build();
    }

    /**
     * 최고관리자 권한으로 RDS 계정을 정리 삭제합니다. 자기 자신은 삭제할 수 없습니다.
     */
    @Transactional
    public UserAccountDeletionService.DeletionResult deleteUser(UUID targetUserId, String operatorSub, String operatorEmail) {
        if (operatorSub != null && !operatorSub.isBlank() && operatorSub.equalsIgnoreCase(targetUserId.toString())) {
            throw new IllegalArgumentException("자기 자신의 계정은 삭제할 수 없습니다.");
        }
        if (operatorEmail != null && !operatorEmail.isBlank()) {
            userRepository.findById(targetUserId).ifPresent(target -> {
                if (target.getEmail() != null && target.getEmail().equalsIgnoreCase(operatorEmail.trim())) {
                    throw new IllegalArgumentException("자기 자신의 계정은 삭제할 수 없습니다.");
                }
            });
        }
        return userAccountDeletionService.deleteByUserId(targetUserId);
    }

    private List<CognitoUserSnapshot> fetchAllCognitoUsers() {
        List<CognitoUserSnapshot> result = new ArrayList<>();
        String paginationToken = null;
        do {
            ListUsersRequest.Builder reqBuilder = ListUsersRequest.builder()
                    .userPoolId(userPoolId)
                    .limit(60);
            if (paginationToken != null && !paginationToken.isBlank()) {
                reqBuilder.paginationToken(paginationToken);
            }
            ListUsersResponse resp = cognitoClient.listUsers(reqBuilder.build());
            if (resp.users() != null) {
                for (UserType cognitoUser : resp.users()) {
                    result.add(toCognitoSnapshot(cognitoUser));
                }
            }
            String nextToken = resp.paginationToken();
            if (nextToken == null || nextToken.isBlank() || nextToken.equals(paginationToken)) {
                break;
            }
            paginationToken = nextToken;
        } while (true);
        return result;
    }

    private CognitoUserSnapshot toCognitoSnapshot(UserType cognitoUser) {
        String sub = null;
        String email = null;
        if (cognitoUser.attributes() != null) {
            for (AttributeType attr : cognitoUser.attributes()) {
                if ("sub".equalsIgnoreCase(attr.name())) {
                    sub = attr.value();
                } else if ("email".equalsIgnoreCase(attr.name())) {
                    email = attr.value();
                }
            }
        }
        return new CognitoUserSnapshot(
                sub,
                cognitoUser.username(),
                email,
                cognitoUser.enabled(),
                cognitoUser.userStatusAsString()
        );
    }

    private Map<UUID, Long> toCountMap(List<Object[]> rows) {
        Map<UUID, Long> map = new HashMap<>();
        if (rows != null) {
            for (Object[] row : rows) {
                if (row[0] instanceof UUID id && row[1] instanceof Number num) {
                    map.put(id, num.longValue());
                }
            }
        }
        return map;
    }

    private CognitoMismatchReportDto.RelatedRecordCounts buildRelatedCounts(RdsAuditSnapshot snapshot, UUID userId) {
        return CognitoMismatchReportDto.RelatedRecordCounts.builder()
                .notices(snapshot.noticeCounts().getOrDefault(userId, 0L))
                .inquiries(snapshot.inquiryCounts().getOrDefault(userId, 0L))
                .inquiryComments(snapshot.commentCounts().getOrDefault(userId, 0L))
                .inbodyRecords(snapshot.inbodyCounts().getOrDefault(userId, 0L))
                .wearableMetrics(snapshot.wearableCounts().getOrDefault(userId, 0L))
                .analysisResults(snapshot.analysisCounts().getOrDefault(userId, 0L))
                .fatigueRecords(snapshot.fatigueCounts().getOrDefault(userId, 0L))
                .coachingMessages(snapshot.coachingCounts().getOrDefault(userId, 0L))
                .build();
    }

    private record CognitoUserSnapshot(String sub, String username, String email, Boolean enabled, String status) {}

    private record RdsUserSnapshot(UUID userId, String email, String nickname, String status, Set<String> roles) {}

    private record RdsAuditSnapshot(
            List<RdsUserSnapshot> users,
            Map<UUID, Long> noticeCounts,
            Map<UUID, Long> inquiryCounts,
            Map<UUID, Long> commentCounts,
            Map<UUID, Long> inbodyCounts,
            Map<UUID, Long> wearableCounts,
            Map<UUID, Long> analysisCounts,
            Map<UUID, Long> fatigueCounts,
            Map<UUID, Long> coachingCounts
    ) {}

    private AdminUserDto toDto(User user) {
        return AdminUserDto.builder()
                .userId(user.getUserId())
                .email(user.getEmail())
                .nickname(user.getNickname())
                .gender(user.getGender())
                .height(user.getHeight())
                .weight(user.getWeight())
                .healthGoal(user.getHealthGoal())
                .status(user.getStatus())
                .createdAt(user.getCreatedAt())
                .lastLoginAt(user.getLastLoginAt())
                .roles(user.getRoles())
                .permissions(user.getPermissions())
                .build();
    }
}
