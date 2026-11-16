package MoaMoa.example.HealthAssistant.config;

import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, CustomJwtGrantedAuthoritiesConverter customJwtGrantedAuthoritiesConverter) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .headers(headers -> headers.frameOptions(frame -> frame.disable()))
                // JWT 기반 인증이므로 세션 사용하지 않음
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // 인증 없이 접근 가능한 공개 경로
                        .requestMatchers(
                                "/api/auth/**",         // 로그인/회원가입 API
                                "/error",               // 에러 응답 경로
                                "/h2-console/**",       // H2 DB 콘솔
                                "/swagger-ui/**",       // Swagger UI
                                "/swagger-ui.html",
                                "/v3/api-docs/**",      // OpenAPI 문서
                                "/api/health-check",    // ALB 헬스체크 전용 공개 엔드포인트
                                "/api/public/**",       // 외부 이벤트/Lambda 동기화 전용 공개 엔드포인트
                                "/actuator/**"          // Prometheus 메트릭 수집 및 헬스체크 공개 엔드포인트
                        ).permitAll()
                        // 회원가입 요청만 비로그인 허용; 조회·수정·삭제는 인증 유지
                        .requestMatchers(HttpMethod.POST, "/api/users").permitAll()
                        // 관리자 전용 경로 — DB에 존재하는 관리자 역할 중 하나 필수
                        .requestMatchers("/api/admin/**", "/api/coaching/admin/**").hasAnyRole("SUPER_ADMIN", "ADMIN", "CS_ADMIN", "MONITORING_ADMIN")
                        // 일반 유저 API 인증 필요
                        .requestMatchers("/api/analysis/jobs", "/api/analysis/jobs/**").authenticated()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().authenticated()
                )
                // Custom JWT 토큰 검증 활성화 (DB 권한 맵핑)
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter(customJwtGrantedAuthoritiesConverter)))
                );

        return http.build();
    }

    /**
     * DB에서 가져온 권한을 Security 컨텍스트에 주입
     */
    private JwtAuthenticationConverter jwtAuthenticationConverter(CustomJwtGrantedAuthoritiesConverter customConverter) {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(customConverter);
        return converter;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowCredentials(true);
        config.setAllowedOriginPatterns(List.of(
                "http://localhost:3000",
                "http://localhost:5173",
                "http://localhost:5174",
                "*"
        ));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
