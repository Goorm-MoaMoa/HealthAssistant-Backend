package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.config.SecurityConfig;
import MoaMoa.example.HealthAssistant.config.CustomJwtGrantedAuthoritiesConverter;
import MoaMoa.example.HealthAssistant.controller.UserController;
import MoaMoa.example.HealthAssistant.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(UserController.class)
@ContextConfiguration(classes = {UserController.class, SecurityConfig.class})
class UserRegistrationSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean UserService service;
    @MockitoBean CustomJwtGrantedAuthoritiesConverter converter;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test void anonymousRegistrationReachesController() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"test@example.test\",\"password\":\"TestPassword123!\"}"))
                .andExpect(status().isCreated());
        verify(service).createUser(any());
    }
    @Test void invalidRegistrationDoesNotCallService() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void otherUserOperationsRemainProtected() throws Exception {
        mvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/users/00000000-0000-0000-0000-000000000001")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/users/00000000-0000-0000-0000-000000000001")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/users/other")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
    @Test void inactiveUserProfileLookupReturnsForbidden() throws Exception {
        when(service.getUserByEmail("inactive@user.test"))
                .thenThrow(new AccessDeniedException("비활성화된 계정입니다. 관리자에게 문의하세요."));
        mvc.perform(get("/api/users/me")
                        .with(jwt().jwt(j -> j.claim("email", "inactive@user.test"))))
                .andExpect(status().isForbidden());
        verify(service).getUserByEmail("inactive@user.test");
    }
}
