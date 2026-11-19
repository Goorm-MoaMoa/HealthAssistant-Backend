package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.config.CustomJwtGrantedAuthoritiesConverter;
import MoaMoa.example.HealthAssistant.config.SecurityConfig;
import MoaMoa.example.HealthAssistant.controller.AdminController;
import MoaMoa.example.HealthAssistant.controller.CognitoSyncController;
import MoaMoa.example.HealthAssistant.dto.admin.CognitoMismatchReportDto;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.exception.ConflictException;
import MoaMoa.example.HealthAssistant.exception.GlobalExceptionHandler;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import MoaMoa.example.HealthAssistant.service.UserAccountDeletionService;
import MoaMoa.example.HealthAssistant.service.admin.AdminService;
import MoaMoa.example.HealthAssistant.service.admin.ErrorLogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = {CognitoSyncController.class, AdminController.class},
        properties = "cognito.sync.secret=test-cognito-sync-secret-minimum-32-bytes"
)
@ContextConfiguration(classes = {
        CognitoSyncController.class,
        AdminController.class,
        SecurityConfig.class,
        CustomJwtGrantedAuthoritiesConverter.class,
        GlobalExceptionHandler.class
})
class CognitoSyncAndAdminWebMvcTest {

    private static final String VALID_SECRET = "test-cognito-sync-secret-minimum-32-bytes";

    @Autowired MockMvc mockMvc;

    @MockitoBean UserAccountDeletionService deletionService;
    @MockitoBean AdminService adminService;
    @MockitoBean UserRepository userRepository;
    @MockitoBean ErrorLogService errorLogService;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void cognitoSyncRejectsMissingOrInvalidSecret() throws Exception {
        String body = "{\"username\":\"user@test.com\",\"eventName\":\"AdminDeleteUser\"}";

        mockMvc.perform(post("/api/public/cognito-sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(post("/api/public/cognito-sync")
                        .header("X-Cognito-Sync-Secret", "wrong-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(deletionService);
    }

    @Test
    void cognitoSyncHardDeletesOnAdminDeleteUserAndDeleteUser() throws Exception {
        UUID deletedId = UUID.randomUUID();
        when(deletionService.deleteByIdentifierIfPresent("victim@test.com"))
                .thenReturn(Optional.of(new UserAccountDeletionService.DeletionResult(
                        deletedId, "victim@test.com", 0L, 0L, null)));

        mockMvc.perform(post("/api/public/cognito-sync")
                        .header("X-Cognito-Sync-Secret", VALID_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"victim@test.com\",\"eventName\":\"AdminDeleteUser\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));

        verify(deletionService).deleteByIdentifierIfPresent("victim@test.com");

        when(deletionService.deleteByIdentifierIfPresent(deletedId.toString())).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/public/cognito-sync")
                        .header("X-Cognito-Sync-Secret", VALID_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + deletedId + "\",\"eventName\":\"DeleteUser\"}"))
                .andExpect(status().isOk());

        verify(deletionService).deleteByIdentifierIfPresent(deletedId.toString());
    }

    @Test
    void cognitoSyncDeactivatesOnDisableEventsAndRejectsUnsupportedEvent() throws Exception {
        when(deletionService.deactivateByIdentifierIfPresent("disabled@test.com")).thenReturn(true);

        mockMvc.perform(post("/api/public/cognito-sync")
                        .header("X-Cognito-Sync-Secret", VALID_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"disabled@test.com\",\"eventName\":\"AdminDisableUser\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));

        verify(deletionService).deactivateByIdentifierIfPresent("disabled@test.com");

        when(deletionService.activateByIdentifierIfPresent("enabled@test.com")).thenReturn(true);

        mockMvc.perform(post("/api/public/cognito-sync")
                        .header("X-Cognito-Sync-Secret", VALID_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"enabled@test.com\",\"eventName\":\"AdminEnableUser\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));

        verify(deletionService).activateByIdentifierIfPresent("enabled@test.com");

        mockMvc.perform(post("/api/public/cognito-sync")
                        .header("X-Cognito-Sync-Secret", VALID_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"user@test.com\",\"eventName\":\"AdminCreateUser\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void cognitoSyncReturnsConflictWhenNoticeSuccessorMissing() throws Exception {
        when(deletionService.deleteByIdentifierIfPresent("last-super@admin.com"))
                .thenThrow(new ConflictException("승계할 활성 SUPER_ADMIN 계정이 없습니다."));

        mockMvc.perform(post("/api/public/cognito-sync")
                        .header("X-Cognito-Sync-Secret", VALID_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"last-super@admin.com\",\"eventName\":\"AdminDeleteUser\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("CONFLICT"));
    }

    @Test
    void mismatchAuditAndAdminDeleteRequireSuperAdminRole() throws Exception {
        UUID targetId = UUID.randomUUID();
        User csAdmin = User.builder()
                .userId(UUID.randomUUID())
                .email("cs@admin.com")
                .nickname("cs")
                .birthDate(LocalDate.of(1990, 1, 1))
                .height(170.0)
                .weight(60.0)
                .healthGoal("ADMIN")
                .roles(Set.of("CS_ADMIN"))
                .build();
        User superAdmin = User.builder()
                .userId(UUID.randomUUID())
                .email("root@admin.com")
                .nickname("root")
                .birthDate(LocalDate.of(1990, 1, 1))
                .height(170.0)
                .weight(60.0)
                .healthGoal("ADMIN")
                .roles(Set.of("SUPER_ADMIN"))
                .build();

        when(userRepository.findByEmail("cs@admin.com")).thenReturn(Optional.of(csAdmin));
        when(userRepository.findByEmail("root@admin.com")).thenReturn(Optional.of(superAdmin));

        when(jwtDecoder.decode("normal-token")).thenReturn(Jwt.withTokenValue("normal-token")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("email", "normal@user.com")
                .claim("cognito:groups", List.of("User"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build());
        when(jwtDecoder.decode("cs-token")).thenReturn(Jwt.withTokenValue("cs-token")
                .header("alg", "RS256")
                .subject(csAdmin.getUserId().toString())
                .claim("email", "cs@admin.com")
                .claim("cognito:groups", List.of("Admin"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build());
        when(jwtDecoder.decode("root-token")).thenReturn(Jwt.withTokenValue("root-token")
                .header("alg", "RS256")
                .subject(superAdmin.getUserId().toString())
                .claim("email", "root@admin.com")
                .claim("cognito:groups", List.of("Admin"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build());

        // 1. 미인증 -> 401
        mockMvc.perform(get("/api/admin/users/cognito-mismatch")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/admin/users/" + targetId)).andExpect(status().isUnauthorized());

        // 2. 일반 사용자(Admin 그룹 없음) -> 403
        mockMvc.perform(get("/api/admin/users/cognito-mismatch")
                        .header("Authorization", "Bearer normal-token"))
                .andExpect(status().isForbidden());

        // 3. CS_ADMIN -> 403
        mockMvc.perform(get("/api/admin/users/cognito-mismatch")
                        .header("Authorization", "Bearer cs-token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/users/" + targetId)
                        .header("Authorization", "Bearer cs-token"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(adminService);

        // 4. SUPER_ADMIN -> 200
        when(adminService.getCognitoMismatchReport()).thenReturn(CognitoMismatchReportDto.builder()
                .totalRdsUsers(13)
                .totalCognitoUsers(8)
                .missingInCognitoCount(5)
                .uuidSubMismatchCount(0)
                .onlyInCognitoCount(0)
                .rdsMismatches(List.of())
                .onlyInCognito(List.of())
                .build());

        mockMvc.perform(get("/api/admin/users/cognito-mismatch")
                        .header("Authorization", "Bearer root-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRdsUsers").value(13))
                .andExpect(jsonPath("$.data.missingInCognitoCount").value(5));

        when(adminService.deleteUser(eq(targetId), any(), eq("root@admin.com")))
                .thenReturn(new UserAccountDeletionService.DeletionResult(targetId, "ghost@admin.com", 0L, 0L, null));

        mockMvc.perform(delete("/api/admin/users/" + targetId)
                        .header("Authorization", "Bearer root-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("ghost@admin.com"));

        // 5. 자기 삭제 400
        when(adminService.deleteUser(eq(superAdmin.getUserId()), any(), eq("root@admin.com")))
                .thenThrow(new IllegalArgumentException("자기 자신의 계정은 삭제할 수 없습니다."));

        mockMvc.perform(delete("/api/admin/users/" + superAdmin.getUserId())
                        .header("Authorization", "Bearer root-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void adminStatusChangePassesOperatorAndInactiveAdminIsBlocked() throws Exception {
        UUID targetId = UUID.randomUUID();
        UUID rootId = UUID.randomUUID();
        User superAdmin = User.builder()
                .userId(rootId)
                .email("root2@admin.com")
                .nickname("root2")
                .birthDate(LocalDate.of(1990, 1, 1))
                .height(170.0)
                .weight(60.0)
                .healthGoal("ADMIN")
                .status("ACTIVE")
                .roles(Set.of("SUPER_ADMIN"))
                .build();
        User inactiveAdmin = User.builder()
                .userId(UUID.randomUUID())
                .email("inactive@admin.com")
                .nickname("inactive")
                .birthDate(LocalDate.of(1990, 1, 1))
                .height(170.0)
                .weight(60.0)
                .healthGoal("ADMIN")
                .status("INACTIVE")
                .roles(Set.of("ADMIN"))
                .build();

        when(userRepository.findByEmail("root2@admin.com")).thenReturn(Optional.of(superAdmin));
        when(userRepository.findByEmail("inactive@admin.com")).thenReturn(Optional.of(inactiveAdmin));
        when(userRepository.findByEmailIgnoreCase("inactive@admin.com")).thenReturn(Optional.of(inactiveAdmin));

        when(jwtDecoder.decode("root2-token")).thenReturn(Jwt.withTokenValue("root2-token")
                .header("alg", "RS256")
                .subject(rootId.toString())
                .claim("email", "root2@admin.com")
                .claim("cognito:groups", List.of("Admin"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build());
        when(jwtDecoder.decode("inactive-admin-token")).thenReturn(Jwt.withTokenValue("inactive-admin-token")
                .header("alg", "RS256")
                .subject(inactiveAdmin.getUserId().toString())
                .claim("email", "inactive@admin.com")
                .claim("cognito:groups", List.of("Admin"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build());

        mockMvc.perform(put("/api/admin/users/" + targetId + "/status")
                        .param("status", "INACTIVE")
                        .header("Authorization", "Bearer root2-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));

        verify(adminService).updateUserStatus(targetId, "INACTIVE", rootId.toString(), "root2@admin.com");

        doThrow(new IllegalArgumentException("자기 자신의 계정은 비활성화할 수 없습니다."))
                .when(adminService)
                .updateUserStatus(rootId, "INACTIVE", rootId.toString(), "root2@admin.com");

        mockMvc.perform(put("/api/admin/users/" + rootId + "/status")
                        .param("status", "INACTIVE")
                        .header("Authorization", "Bearer root2-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // 비활성화된 관리자는 이미 발급된 JWT가 있더라도 관리자 API 및 /api/admin/me 접근 차단 (403)
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer inactive-admin-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/me")
                        .header("Authorization", "Bearer inactive-admin-token"))
                .andExpect(status().isForbidden());
    }
}
