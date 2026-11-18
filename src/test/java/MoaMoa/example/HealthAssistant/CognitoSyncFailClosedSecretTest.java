package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.config.CustomJwtGrantedAuthoritiesConverter;
import MoaMoa.example.HealthAssistant.config.SecurityConfig;
import MoaMoa.example.HealthAssistant.controller.CognitoSyncController;
import MoaMoa.example.HealthAssistant.exception.GlobalExceptionHandler;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import MoaMoa.example.HealthAssistant.service.UserAccountDeletionService;
import MoaMoa.example.HealthAssistant.service.admin.ErrorLogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = CognitoSyncController.class,
        properties = "cognito.sync.secret=too-short"
)
@ContextConfiguration(classes = {
        CognitoSyncController.class,
        SecurityConfig.class,
        CustomJwtGrantedAuthoritiesConverter.class,
        GlobalExceptionHandler.class
})
class CognitoSyncFailClosedSecretTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean UserAccountDeletionService deletionService;
    @MockitoBean UserRepository userRepository;
    @MockitoBean ErrorLogService errorLogService;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void failsClosedWhenConfiguredSecretIsTooShortEvenIfHeaderMatches() throws Exception {
        mockMvc.perform(post("/api/public/cognito-sync")
                        .header("X-Cognito-Sync-Secret", "too-short")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"user@test.com\",\"eventName\":\"AdminDeleteUser\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(deletionService);
    }
}
