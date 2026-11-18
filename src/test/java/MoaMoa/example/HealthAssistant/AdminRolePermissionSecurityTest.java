package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.config.CustomJwtGrantedAuthoritiesConverter;
import MoaMoa.example.HealthAssistant.config.SecurityConfig;
import MoaMoa.example.HealthAssistant.controller.*;
import MoaMoa.example.HealthAssistant.controller.push.PushController;
import MoaMoa.example.HealthAssistant.dto.admin.ServiceSettingDto;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.exception.GlobalExceptionHandler;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import MoaMoa.example.HealthAssistant.service.UserAccountDeletionService;
import MoaMoa.example.HealthAssistant.service.admin.*;
import MoaMoa.example.HealthAssistant.service.analysis.CoachingService;
import MoaMoa.example.HealthAssistant.service.board.InquiryService;
import MoaMoa.example.HealthAssistant.service.board.NoticeService;
import MoaMoa.example.HealthAssistant.service.push.PushService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AdminController.class,
        InquiryController.class,
        NoticeController.class,
        ErrorLogController.class,
        AdminCoachingController.class,
        PushController.class,
        ServiceSettingController.class,
        MaintenanceScheduleController.class,
        AuditLogController.class
})
@ContextConfiguration(classes = {
        AdminController.class,
        InquiryController.class,
        NoticeController.class,
        ErrorLogController.class,
        AdminCoachingController.class,
        PushController.class,
        ServiceSettingController.class,
        MaintenanceScheduleController.class,
        AuditLogController.class,
        SecurityConfig.class,
        CustomJwtGrantedAuthoritiesConverter.class,
        GlobalExceptionHandler.class
})
class AdminRolePermissionSecurityTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean AdminService adminService;
    @MockitoBean UserAccountDeletionService deletionService;
    @MockitoBean UserRepository userRepository;
    @MockitoBean InquiryService inquiryService;
    @MockitoBean NoticeService noticeService;
    @MockitoBean ErrorLogService errorLogService;
    @MockitoBean CoachingService coachingService;
    @MockitoBean PushService pushService;
    @MockitoBean ServiceSettingService serviceSettingService;
    @MockitoBean MaintenanceScheduleService maintenanceScheduleService;
    @MockitoBean AuditLogService auditLogService;
    @MockitoBean JwtDecoder jwtDecoder;

    private void stubAdmin(String token, String email, String role, Set<String> permissions) {
        User admin = User.builder()
                .userId(UUID.randomUUID())
                .email(email)
                .nickname(role)
                .birthDate(LocalDate.of(1990, 1, 1))
                .height(170.0)
                .weight(60.0)
                .healthGoal("ADMIN")
                .roles(Set.of(role))
                .permissions(permissions)
                .build();
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(admin));
        when(userRepository.findByEmailIgnoreCase(email)).thenReturn(Optional.of(admin));
        when(jwtDecoder.decode(token)).thenReturn(Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .subject(admin.getUserId().toString())
                .claim("email", email)
                .claim("cognito:groups", List.of("Admin"))
                .issuer("https://cognito-idp.ap-northeast-2.amazonaws.com/ap-northeast-2_test")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build());
    }

    @BeforeEach
    void setUp() {
        stubAdmin("super-token", "super@admin.com", "SUPER_ADMIN", Set.of());
        stubAdmin("admin-token", "ops@admin.com", "ADMIN", Set.of());
        stubAdmin("cs-token", "csadmin@admin.com", "CS_ADMIN", Set.of());
        stubAdmin("mon-token", "monitoring@admin.com", "MONITORING_ADMIN", Set.of());

        when(jwtDecoder.decode("user-token")).thenReturn(Jwt.withTokenValue("user-token")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("email", "mobile@user.com")
                .claim("cognito:groups", List.of("User"))
                .issuer("https://cognito-idp.ap-northeast-2.amazonaws.com/ap-northeast-2_test")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build());

        when(adminService.getAllUsers(any(Pageable.class))).thenReturn(Page.empty());
        when(inquiryService.getAllInquiries(any(Pageable.class))).thenReturn(Page.empty());
        when(errorLogService.getErrorLogs(any(), any(), anyInt(), anyInt())).thenReturn(Page.empty());
        when(coachingService.getAllCoachingMessages(any(Pageable.class))).thenReturn(Page.empty());
        when(pushService.getPushHistory(anyInt(), anyInt())).thenReturn(Page.empty());
        when(serviceSettingService.getSetting()).thenReturn(ServiceSettingDto.builder().build());
        when(serviceSettingService.updateSetting(any(), any())).thenReturn(ServiceSettingDto.builder().build());
        when(maintenanceScheduleService.getAll()).thenReturn(List.of());
        when(auditLogService.searchLogs(any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(Page.empty());
    }

    @Test
    void adminMeResolvesCanonicalDefaultPermissionsForEachRole() throws Exception {
        mockMvc.perform(get("/api/admin/me").header("Authorization", "Bearer super-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permissions", hasSize(10)));

        mockMvc.perform(get("/api/admin/me").header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permissions", hasSize(8)))
                .andExpect(jsonPath("$.data.permissions", containsInAnyOrder(
                        "DASHBOARD_READ", "INQUIRY_MANAGE", "NOTICE_MANAGE", "USER_MANAGE",
                        "COACHING_MANAGE", "PUSH_MANAGE", "SERVICE_SETTING", "AUDIT_LOG_READ"
                )));

        mockMvc.perform(get("/api/admin/me").header("Authorization", "Bearer cs-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permissions", hasSize(5)))
                .andExpect(jsonPath("$.data.permissions", containsInAnyOrder(
                        "DASHBOARD_READ", "INQUIRY_MANAGE", "NOTICE_MANAGE", "USER_MANAGE", "AUDIT_LOG_READ"
                )));

        mockMvc.perform(get("/api/admin/me").header("Authorization", "Bearer mon-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permissions", hasSize(4)))
                .andExpect(jsonPath("$.data.permissions", containsInAnyOrder(
                        "DASHBOARD_READ", "ERROR_LOG_MANAGE", "SERVICE_SETTING", "AUDIT_LOG_READ"
                )));
    }

    @Test
    void roleAccessMatrixIsEnforcedConsistentlyAcrossAdminControllers() throws Exception {
        // 1. 사용자 관리: SUPER_ADMIN, ADMIN, CS_ADMIN 허용 / MONITORING_ADMIN 403
        for (String tok : List.of("super-token", "admin-token", "cs-token")) {
            mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + tok))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer mon-token"))
                .andExpect(status().isForbidden());

        // 2. 문의/신고 관리: SUPER_ADMIN, ADMIN, CS_ADMIN 허용 / MONITORING_ADMIN 403
        for (String tok : List.of("super-token", "admin-token", "cs-token")) {
            mockMvc.perform(get("/api/inquiries/admin").header("Authorization", "Bearer " + tok))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/inquiries/admin").header("Authorization", "Bearer mon-token"))
                .andExpect(status().isForbidden());

        // 3. 공지사항 작성: SUPER_ADMIN, ADMIN, CS_ADMIN 허용 / MONITORING_ADMIN 403
        String noticeJson = "{\"title\":\"점검 공지\",\"content\":\"안내\"}";
        for (String tok : List.of("super-token", "admin-token", "cs-token")) {
            mockMvc.perform(post("/api/notices")
                            .header("Authorization", "Bearer " + tok)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(noticeJson))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/notices")
                        .header("Authorization", "Bearer mon-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(noticeJson))
                .andExpect(status().isForbidden());

        // 4. 오류 로그: SUPER_ADMIN, MONITORING_ADMIN 허용 / ADMIN, CS_ADMIN 403
        for (String tok : List.of("super-token", "mon-token")) {
            mockMvc.perform(get("/api/admin/errors").header("Authorization", "Bearer " + tok))
                    .andExpect(status().isOk());
        }
        for (String tok : List.of("admin-token", "cs-token")) {
            mockMvc.perform(get("/api/admin/errors").header("Authorization", "Bearer " + tok))
                    .andExpect(status().isForbidden());
        }

        // 5. 코칭/푸시 관리: SUPER_ADMIN, ADMIN 허용 / CS_ADMIN, MONITORING_ADMIN 403
        for (String tok : List.of("super-token", "admin-token")) {
            mockMvc.perform(get("/api/admin/coaching/messages").header("Authorization", "Bearer " + tok))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/admin/push").header("Authorization", "Bearer " + tok))
                    .andExpect(status().isOk());
        }
        for (String tok : List.of("cs-token", "mon-token")) {
            mockMvc.perform(get("/api/admin/coaching/messages").header("Authorization", "Bearer " + tok))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/admin/push").header("Authorization", "Bearer " + tok))
                    .andExpect(status().isForbidden());
        }

        // 모바일 앱 FCM 토큰 등록 API는 일반 인증 유저에게 계속 허용
        mockMvc.perform(post("/api/push/token")
                        .header("Authorization", "Bearer user-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fcmToken\":\"token-123\",\"deviceType\":\"ANDROID\"}"))
                .andExpect(status().isOk());

        // 6. 서비스 설정 / 점검 일정: GET은 SUPER_ADMIN, ADMIN, MONITORING_ADMIN / 변경은 권한별 차등
        for (String tok : List.of("super-token", "admin-token", "mon-token")) {
            mockMvc.perform(get("/api/admin/service-settings").header("Authorization", "Bearer " + tok))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/admin/maintenance-schedules").header("Authorization", "Bearer " + tok))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/admin/service-settings").header("Authorization", "Bearer cs-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/maintenance-schedules").header("Authorization", "Bearer cs-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/admin/service-settings")
                        .header("Authorization", "Bearer super-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"maintenanceEnabled\":false}"))
                .andExpect(status().isOk());
        for (String tok : List.of("admin-token", "cs-token", "mon-token")) {
            mockMvc.perform(put("/api/admin/service-settings")
                            .header("Authorization", "Bearer " + tok)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"maintenanceEnabled\":false}"))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(post("/api/admin/maintenance-schedules")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/maintenance-schedules")
                        .header("Authorization", "Bearer mon-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        // 7. 감사 이력 조회: 4개 역할 모두 허용, 일반 유저 차단
        for (String tok : List.of("super-token", "admin-token", "cs-token", "mon-token")) {
            mockMvc.perform(get("/api/admin/audit-logs").header("Authorization", "Bearer " + tok))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/admin/audit-logs").header("Authorization", "Bearer user-token"))
                .andExpect(status().isForbidden());
    }
}
