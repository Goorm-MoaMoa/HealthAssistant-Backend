package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.config.*;
import MoaMoa.example.HealthAssistant.controller.analysis.CoachingController;
import MoaMoa.example.HealthAssistant.service.analysis.CoachingService;
import MoaMoa.example.HealthAssistant.service.admin.ErrorLogService;
import MoaMoa.example.HealthAssistant.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CoachingController.class)
@ContextConfiguration(classes = {CoachingController.class, SecurityConfig.class, GlobalExceptionHandler.class})
class CoachingAdminSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean CoachingService service;
    @MockitoBean CustomJwtGrantedAuthoritiesConverter converter;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean ErrorLogService errorLogService;

    @Test void anonymousCannotReadAllUsersCoaching() throws Exception {
        mvc.perform(get("/api/coaching/admin/messages")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test void regularUserCannotReadAllUsersCoaching() throws Exception {
        mvc.perform(get("/api/coaching/admin/messages")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUPER_ADMIN", "ADMIN", "CS_ADMIN", "MONITORING_ADMIN"})
    void existingAdminRolesCanReadCoaching(String role) throws Exception {
        when(service.getAllCoachingMessages(0, 50)).thenReturn(Page.empty());
        mvc.perform(get("/api/coaching/admin/messages")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role))))
                .andExpect(status().isOk());
        verify(service).getAllCoachingMessages(0, 50);
    }
}
