package MoaMoa.example.HealthAssistant.runner;

import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.UUID;

@Component
@Profile("!prod")
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;

    public DataInitializer(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() == 0) {
            User user = User.builder()
                    .email("test@moamoa.com")
                    .nickname("테스터")
                    .birthDate(LocalDate.of(1995, 5, 15))
                    .gender("남성")
                    .height(175.0)
                    .weight(70.0)
                    .healthGoal("DIET")
                    .phone("010-1234-5678")
                    .status("ACTIVE")
                    .lastLoginAt(java.time.LocalDateTime.now())
                    .lastLoginIp("127.0.0.1")
                    .build();

            userRepository.save(user);
            System.out.println("테스트 데이터 저장");
        }
    }
}