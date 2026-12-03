package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.dto.UserCreateRequestDto;
import MoaMoa.example.HealthAssistant.dto.UserResponseDto;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import MoaMoa.example.HealthAssistant.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminAddUserToGroupRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminAddUserToGroupResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminCreateUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminCreateUserResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDeleteUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserType;

import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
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
@ContextConfiguration(classes = UserServiceSignupH2IntegrationTest.Config.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class UserServiceSignupH2IntegrationTest {

    @Configuration
    @EnableJpaAuditing
    @EntityScan("MoaMoa.example.HealthAssistant.entity")
    @EnableJpaRepositories("MoaMoa.example.HealthAssistant.repository")
    @Import({UserService.class})
    static class Config {
        @Bean
        TransactionTemplate transactionTemplate(PlatformTransactionManager transactionManager) {
            return new TransactionTemplate(transactionManager);
        }
    }

    @Autowired UserService userService;
    @Autowired UserRepository userRepository;
    @Autowired TransactionTemplate transactionTemplate;
    @MockitoBean CognitoIdentityProviderClient cognitoClient;

    @BeforeEach
    void setUp() {
        reset(cognitoClient);
        transactionTemplate.executeWithoutResult(status -> userRepository.deleteAll());
    }

    @Test
    void createUserPersistsInDatabaseWithoutHoldingTransactionDuringCognitoCall() {
        UUID cognitoSub = UUID.randomUUID();
        String email = "signup-fix@healthassistant.cloud";
        AtomicBoolean txActiveDuringCognito = new AtomicBoolean(true);

        when(cognitoClient.adminCreateUser(any(AdminCreateUserRequest.class))).thenAnswer(inv -> {
            txActiveDuringCognito.set(TransactionSynchronizationManager.isActualTransactionActive());
            return AdminCreateUserResponse.builder()
                    .user(UserType.builder()
                            .username(email)
                            .attributes(AttributeType.builder().name("sub").value(cognitoSub.toString()).build())
                            .build())
                    .build();
        });
        when(cognitoClient.adminAddUserToGroup(any(AdminAddUserToGroupRequest.class)))
                .thenReturn(AdminAddUserToGroupResponse.builder().build());

        UserCreateRequestDto dto = new UserCreateRequestDto(
                email,
                "TestPass1234!",
                "회원가입검증",
                LocalDate.of(1995, 1, 1),
                175.0,
                70.5,
                "HEALTH_MAINTENANCE"
        );

        UserResponseDto created = userService.createUser(dto);

        assertThat(txActiveDuringCognito.get())
                .as("Cognito 외부 호출 시에는 DB 트랜잭션을 점유하지 않아야 함")
                .isFalse();
        assertThat(created.getUserId()).isEqualTo(cognitoSub);

        // 실제 DB에 커밋되었는지 새 조회로 검증 (기존 버그에서는 여기서 Empty 반환)
        User persisted = userRepository.findByEmail(email).orElse(null);
        assertThat(persisted).isNotNull();
        assertThat(persisted.getUserId()).isEqualTo(cognitoSub);
        assertThat(persisted.getNickname()).isEqualTo("회원가입검증");
        assertThat(persisted.getStatus()).isEqualTo("ACTIVE");

        // 로그인 직후 호출되는 getUserByEmail(/api/users/me)도 정상 반환 검증
        UserResponseDto fetched = userService.getUserByEmail(email);
        assertThat(fetched.getUserId()).isEqualTo(cognitoSub);
        assertThat(fetched.getEmail()).isEqualTo(email);
    }

    @Test
    void createUserDeletesCognitoUserWhenDbPersistFails() {
        UUID existingId = UUID.randomUUID();
        String existingEmail = "race-dup@healthassistant.cloud";

        when(cognitoClient.adminCreateUser(any(AdminCreateUserRequest.class))).thenAnswer(inv -> {
            // Cognito 생성 직후 동일 이메일이 먼저 DB에 삽입된 동시성 충돌 재현
            transactionTemplate.executeWithoutResult(status -> userRepository.saveAndFlush(
                    User.builder()
                            .userId(existingId)
                            .email(existingEmail)
                            .nickname("기존선점")
                            .birthDate(LocalDate.of(1990, 1, 1))
                            .height(170.0)
                            .weight(65.0)
                            .healthGoal("DIET")
                            .build()
            ));
            return AdminCreateUserResponse.builder()
                    .user(UserType.builder()
                            .username(existingEmail)
                            .attributes(AttributeType.builder().name("sub").value(UUID.randomUUID().toString()).build())
                            .build())
                    .build();
        });
        when(cognitoClient.adminAddUserToGroup(any(AdminAddUserToGroupRequest.class)))
                .thenReturn(AdminAddUserToGroupResponse.builder().build());

        UserCreateRequestDto dto = new UserCreateRequestDto(
                existingEmail,
                "TestPass1234!",
                "후발가입",
                LocalDate.of(1995, 1, 1),
                175.0,
                70.5,
                "HEALTH_MAINTENANCE"
        );

        assertThatThrownBy(() -> userService.createUser(dto))
                .isInstanceOf(RuntimeException.class);

        verify(cognitoClient).adminDeleteUser(any(AdminDeleteUserRequest.class));
    }
}
