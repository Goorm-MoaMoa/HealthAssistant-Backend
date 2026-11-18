package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.config.SecurityConfig;
import MoaMoa.example.HealthAssistant.config.CustomJwtGrantedAuthoritiesConverter;
import MoaMoa.example.HealthAssistant.exception.GlobalExceptionHandler;
import MoaMoa.example.HealthAssistant.service.admin.ErrorLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(properties = {"springdoc.api-docs.enabled=false", "springdoc.swagger-ui.enabled=false"})
@ContextConfiguration(classes = {DocumentationNotFoundTest.ProbeController.class,
        GlobalExceptionHandler.class, SecurityConfig.class})
class DocumentationNotFoundTest {
    @Autowired MockMvc mvc;
    @MockitoBean ErrorLogService errorLogService;
    @MockitoBean JwtDecoder jwtDecoder;
    @MockitoBean CustomJwtGrantedAuthoritiesConverter converter;

    @ParameterizedTest
    @ValueSource(strings = {"/swagger-ui/index.html", "/swagger-ui.html", "/v3/api-docs", "/v3/api-docs/swagger-config"})
    void missingDocumentationReturns404WithoutDatabaseErrorLogging(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("요청한 리소스를 찾을 수 없습니다."))
                .andExpect(result -> assertInstanceOf(NoResourceFoundException.class, result.getResolvedException()));
        verifyNoInteractions(errorLogService);
    }

    @Test void protectedApiStillRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
    }

    @Test void ordinaryEndpointStillResponds() throws Exception {
        mvc.perform(get("/api/public/scenario24-ok")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test void unexpectedExceptionStillReturns500AndIsLogged() throws Exception {
        mvc.perform(get("/api/public/scenario24-error")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("INTERNAL_ERROR"));
        verify(errorLogService).saveErrorLog(any(IllegalStateException.class), any(), isNull());
    }

    @RestController
    static class ProbeController {
        @GetMapping("/api/public/scenario24-ok") Map<String, String> ok() { return Map.of("status", "UP"); }
        @GetMapping("/api/public/scenario24-error") void error() { throw new IllegalStateException("test-only failure"); }
    }
}
