package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.config.SecurityConfig;
import MoaMoa.example.HealthAssistant.config.CustomJwtGrantedAuthoritiesConverter;
import MoaMoa.example.HealthAssistant.controller.analysis.AnalysisJobController;
import MoaMoa.example.HealthAssistant.dto.analysis.AnalysisJobResponse;
import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisJob;
import MoaMoa.example.HealthAssistant.service.analysis.AnalysisJobService;
import MoaMoa.example.HealthAssistant.service.admin.ErrorLogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.time.*;
import java.util.UUID;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AnalysisJobController.class)
@ContextConfiguration(classes = {AnalysisJobController.class, SecurityConfig.class,
        MoaMoa.example.HealthAssistant.exception.GlobalExceptionHandler.class})
class AnalysisJobApiTest {
    @Autowired MockMvc mvc;
    @MockitoBean AnalysisJobService service;
    @MockitoBean CustomJwtGrantedAuthoritiesConverter converter;
    @MockitoBean JwtDecoder jwtDecoder;
    @MockitoBean ErrorLogService errorLogService;

    @Test void anonymousRequestsAreRejected() throws Exception {
        mvc.perform(post("/api/analysis/jobs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/analysis/jobs/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test void invalidJobIdReturns400WithoutCallingService() throws Exception {
        mvc.perform(get("/api/analysis/jobs/not-a-uuid")
                        .with(jwt().jwt(j -> j.claim("email", "owner@example.test"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(service);
    }

    @Test void acceptedResponseIncludesJobLocationAndMatchingStatus() throws Exception {
        var id = UUID.randomUUID();
        when(service.request("owner@example.test", "test-key")).thenReturn(new AnalysisJobResponse(id,
                AnalysisJob.Status.PENDING, LocalDate.of(2026, 9, 15), Instant.parse("2026-09-15T10:00:00Z")));
        mvc.perform(post("/api/analysis/jobs").header("Idempotency-Key", "test-key").with(jwt().jwt(j -> j.claim("email", "owner@example.test"))))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "/api/analysis/jobs/" + id))
                .andExpect(jsonPath("$.status").value(202))
                .andExpect(jsonPath("$.data.jobId").value(id.toString()))
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        verify(service).request("owner@example.test", "test-key");
    }
}
