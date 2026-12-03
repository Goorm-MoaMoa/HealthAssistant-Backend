package MoaMoa.example.HealthAssistant.service;

import MoaMoa.example.HealthAssistant.dto.UserCreateRequestDto;
import MoaMoa.example.HealthAssistant.dto.UserResponseDto;
import MoaMoa.example.HealthAssistant.dto.UserUpdateRequestDto;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminAddUserToGroupRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminCreateUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDeleteUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.MessageActionType;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final CognitoIdentityProviderClient cognitoClient;
    private final MoaMoa.example.HealthAssistant.repository.AnalysisJobRepository analysisJobs;
    private final MoaMoa.example.HealthAssistant.repository.AnalysisOutboxRepository analysisOutbox;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.cognito.user-pool-id}")
    private String userPoolId;

    @Transactional(readOnly = true)
    public List<UserResponseDto> getAllUsers() {
        return userRepository.findAll().stream()
                .map(this::toResponseDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public UserResponseDto getUserById(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId));
        return toResponseDto(user);
    }

    @Transactional(readOnly = true)
    public UserResponseDto getUserByEmail(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("해당 이메일의 유저를 찾을 수 없습니다. Email: " + email));
        if (user.getStatus() != null && !"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw new org.springframework.security.access.AccessDeniedException("비활성화된 계정입니다. 관리자에게 문의하세요.");
        }
        return toResponseDto(user);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public UserResponseDto createUser(UserCreateRequestDto dto) {
        // 0. 짧은 읽기 트랜잭션으로 DB 이메일 중복 사전 체크 후 커넥션 즉시 반환
        Boolean exists = transactionTemplate.execute(status -> userRepository.existsByEmail(dto.getEmail()));
        if (Boolean.TRUE.equals(exists)) {
            throw new IllegalArgumentException("이미 가입된 이메일입니다: " + dto.getEmail());
        }

        // 1. AWS Cognito에 유저 생성 (트랜잭션 밖에서 실행 — DB 커넥션 미점유)
        String cognitoSub = null;
        try {
            AdminCreateUserRequest cognitoRequest = AdminCreateUserRequest.builder()
                    .userPoolId(userPoolId)
                    .username(dto.getEmail())
                    .userAttributes(
                            AttributeType.builder().name("email").value(dto.getEmail()).build(),
                            AttributeType.builder().name("email_verified").value("true").build()
                    )
                    .temporaryPassword(dto.getPassword())
                    .messageAction(MessageActionType.SUPPRESS)
                    .build();

            software.amazon.awssdk.services.cognitoidentityprovider.model.AdminCreateUserResponse cognitoResp = cognitoClient.adminCreateUser(cognitoRequest);

            if (cognitoResp.user() != null && cognitoResp.user().attributes() != null) {
                cognitoSub = cognitoResp.user().attributes().stream()
                        .filter(attr -> "sub".equalsIgnoreCase(attr.name()))
                        .map(AttributeType::value)
                        .findFirst()
                        .orElse(null);
            }
            
            // 그룹(User)에 추가 (권한 부여용)
            AdminAddUserToGroupRequest groupRequest = AdminAddUserToGroupRequest.builder()
                    .userPoolId(userPoolId)
                    .username(dto.getEmail())
                    .groupName("User")
                    .build();
            cognitoClient.adminAddUserToGroup(groupRequest);

        } catch (software.amazon.awssdk.core.exception.SdkException e) {
            // Cognito SDK 서비스/네트워크 장애 예외는 GlobalExceptionHandler가 503/400으로 격리 처리하도록 전파
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("회원가입 처리 중 오류가 발생했습니다: " + e.getMessage(), e);
        }

        // 2. 자체 DB에 유저 저장 (Cognito sub를 user_id로 사용)
        User user = User.builder()
                .userId(cognitoSub != null ? UUID.fromString(cognitoSub) : null)
                .email(dto.getEmail())
                .nickname(dto.getNickname())
                .birthDate(dto.getBirthDate())
                .height(dto.getHeight())
                .weight(dto.getWeight())
                .healthGoal(dto.getHealthGoal())
                .build();

        try {
            User savedUser = transactionTemplate.execute(status -> userRepository.saveAndFlush(user));
            return toResponseDto(savedUser);
        } catch (RuntimeException dbEx) {
            // DB 저장 실패 시 방금 생성한 Cognito 계정을 보상 삭제하여 고아 계정 방지
            try {
                cognitoClient.adminDeleteUser(AdminDeleteUserRequest.builder()
                        .userPoolId(userPoolId)
                        .username(dto.getEmail())
                        .build());
            } catch (Exception cleanupEx) {
                log.warn("DB 저장 실패 후 Cognito 보상 삭제 실패 (email={}): {}", dto.getEmail(), cleanupEx.getMessage());
            }
            throw dbEx;
        }
    }

    @Transactional
    public UserResponseDto updateUser(UUID userId, UserUpdateRequestDto dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId));

        if (dto.getNickname() != null) user.setNickname(dto.getNickname());
        if (dto.getBirthDate() != null) user.setBirthDate(dto.getBirthDate());
        if (dto.getHeight() != null) user.setHeight(dto.getHeight());
        if (dto.getWeight() != null) user.setWeight(dto.getWeight());
        if (dto.getHealthGoal() != null) user.setHealthGoal(dto.getHealthGoal());

        return toResponseDto(user);
    }

    @Transactional
    public void deleteUser(UUID userId) {
        userRepository.lockById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId));
        analysisOutbox.deleteByJob_UserId(userId);
        analysisOutbox.flush();
        analysisJobs.deleteByUserId(userId);
        analysisJobs.flush();
        userRepository.deleteById(userId);
    }

    private UserResponseDto toResponseDto(User user) {
        return UserResponseDto.builder()
                .userId(user.getUserId())
                .email(user.getEmail())
                .nickname(user.getNickname())
                .birthDate(user.getBirthDate())
                .gender(user.getGender())
                .height(user.getHeight())
                .weight(user.getWeight())
                .healthGoal(user.getHealthGoal())
                .status(user.getStatus())
                .phone(user.getPhone())
                .createdAt(user.getCreatedAt())
                .lastLoginAt(user.getLastLoginAt())
                .lastLoginIp(user.getLastLoginIp())
                .build();
    }
}
