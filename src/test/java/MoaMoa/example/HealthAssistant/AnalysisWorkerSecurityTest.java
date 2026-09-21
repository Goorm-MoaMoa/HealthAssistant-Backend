package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.config.*;
import MoaMoa.example.HealthAssistant.controller.analysis.AnalysisWorkerController;
import MoaMoa.example.HealthAssistant.service.analysis.AnalysisWorkerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value=AnalysisWorkerController.class, properties="analysis.worker.secret=local-test-only-01234567890123456789")
@ContextConfiguration(classes={AnalysisWorkerController.class,AnalysisWorkerSecurityConfig.class,SecurityConfig.class})
class AnalysisWorkerSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean AnalysisWorkerService worker;
    @MockitoBean CustomJwtGrantedAuthoritiesConverter converter;
    @MockitoBean JwtDecoder decoder;
    String path="/internal/analysis/jobs/00000000-0000-0000-0000-000000000001/claim";

    @Test void anonymousDenied() throws Exception {
        mvc.perform(post(path)).andExpect(status().isUnauthorized()); verifyNoInteractions(worker);
    }
    @Test void mobileJwtDoesNotGrantWorkerAccess() throws Exception {
        mvc.perform(post(path).with(jwt())).andExpect(status().isUnauthorized()); verifyNoInteractions(worker);
    }
    @Test void incorrectSecretDenied() throws Exception {
        mvc.perform(post(path).header("X-Worker-Secret","wrong")).andExpect(status().isUnauthorized()); verifyNoInteractions(worker);
    }
    @Test void workerSecretAllowsClaim() throws Exception {
        mvc.perform(post(path).header("X-Worker-Secret","local-test-only-01234567890123456789"))
                .andExpect(status().isOk()); verify(worker).claim(any());
    }
}
