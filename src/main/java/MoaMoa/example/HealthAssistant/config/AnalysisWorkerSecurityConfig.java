package MoaMoa.example.HealthAssistant.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Configuration
public class AnalysisWorkerSecurityConfig {
    @Bean @Order(1)
    SecurityFilterChain workerSecurity(HttpSecurity http,
            @Value("${analysis.worker.secret:}") String secret) throws Exception {
        // Separate chain: a mobile JWT can never grant access to these callbacks.
        return http.securityMatcher("/internal/analysis/**")
                .csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new OncePerRequestFilter() {
                    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                            throws ServletException, IOException {
                        String supplied = req.getHeader("X-Worker-Secret");
                        if (secret.isBlank() || secret.length() < 32 || supplied == null || !MessageDigest.isEqual(
                                secret.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))) {
                            res.setStatus(401); return;
                        }
                        chain.doFilter(req, res);
                    }
                }, UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(a -> a.anyRequest().permitAll()).build();
    }
}
