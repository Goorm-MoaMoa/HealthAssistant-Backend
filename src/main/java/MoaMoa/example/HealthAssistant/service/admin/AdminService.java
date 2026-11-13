package MoaMoa.example.HealthAssistant.service.admin;

import MoaMoa.example.HealthAssistant.dto.admin.AdminCreateRequestDto;
import MoaMoa.example.HealthAssistant.dto.admin.AdminStatisticsDto;
import MoaMoa.example.HealthAssistant.dto.admin.AdminUserDto;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.AnalysisResultRepository;
import MoaMoa.example.HealthAssistant.repository.CoachingMessageRepository;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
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
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final AnalysisResultRepository analysisResultRepository;
    private final CoachingMessageRepository coachingMessageRepository;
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
     * 유저 상태 변경 (예: ACTIVE -> INACTIVE / BANNED)
     */
    @Transactional
    public void updateUserStatus(UUID userId, String newStatus) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId));
        
        user.setStatus(newStatus);
        log.info("관리자가 유저 {} 의 상태를 {} 로 변경했습니다.", userId, newStatus);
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
