package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.Map;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class FullIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MoaMoa.example.HealthAssistant.repository.InbodyRecordRepository inbodyRecordRepository;

    @BeforeEach
    void setUp() {
        inbodyRecordRepository.deleteAll();

        if (userRepository.findByEmail("test@test.com").isEmpty()) {
            User user = User.builder()
                    .email("test@test.com")
                    .nickname("TestUser")
                    .birthDate(LocalDate.of(1990, 1, 1))
                    .height(175.0)
                    .weight(70.0)
                    .healthGoal("DIET")
                    .build();
            userRepository.save(user);
        }

        if (userRepository.findByEmail("admin@test.com").isEmpty()) {
            User admin = User.builder()
                    .email("admin@test.com")
                    .nickname("AdminUser")
                    .birthDate(LocalDate.of(1985, 1, 1))
                    .height(180.0)
                    .weight(75.0)
                    .healthGoal("ADMIN")
                    .build();
            admin.getRoles().add("SUPER_ADMIN");
            userRepository.save(admin);
        }
    }

    @Test
    @DisplayName("기능 1: 인바디 데이터 등록 및 같은 날짜 중복 시 예외(409 Conflict) 발생 확인")
    void testInbodyRegistration() throws Exception {
        Map<String, Object> inbodyData = Map.of(
                "measuredDate", LocalDate.now().toString(),
                "weight", 70.0,
                "skeletalMuscleMass", 35.0,
                "bodyFatPercentage", 15.0,
                "basalMetabolicRate", 1600.0,
                "bmi", 22.0
        );

        // 1. 최초 저장 성공 확인
        mockMvc.perform(post("/api/records/inbody")
                        .with(jwt().jwt(builder -> builder.subject("test-sub").claim("email", "test@test.com")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inbodyData)))
                .andExpect(status().isOk());

        // 2. 같은 날짜에 다시 저장 시 409 Conflict 발생 확인 (DuplicateRecordException)
        mockMvc.perform(post("/api/records/inbody")
                        .with(jwt().jwt(builder -> builder.subject("test-sub").claim("email", "test@test.com")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inbodyData)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("해당 날짜에 이미 인바디 기록이 존재합니다. 덮어쓰시겠습니까?"));
    }

    @Test
    @DisplayName("기능 2: 일반 이용자는 공지사항 열람만 가능, 작성 시 차단")
    void testNoticeBoardAsUser() throws Exception {
        // 일반 유저 열람 성공
        mockMvc.perform(get("/api/notices")
                        .with(jwt().jwt(builder -> builder.subject("test-sub").claim("email", "test@test.com"))))
                .andExpect(status().isOk());

        // 일반 유저 작성 실패 (403 Forbidden)
        Map<String, Object> noticeData = Map.of("title", "Test", "content", "Test");
        mockMvc.perform(post("/api/notices")
                        .with(jwt().jwt(builder -> builder.subject("test-sub").claim("email", "test@test.com"))
                                   .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(noticeData)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("기능 3: 최고관리자는 공지사항 작성 가능")
    void testNoticeBoardAsAdmin() throws Exception {
        Map<String, Object> noticeData = Map.of("title", "Test Notice", "content", "Test Content");
        
        mockMvc.perform(post("/api/notices")
                        .with(jwt().jwt(builder -> builder.subject("test-admin").claim("email", "admin@test.com"))
                                   .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_SUPER_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(noticeData)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Test Notice"));
    }
}
