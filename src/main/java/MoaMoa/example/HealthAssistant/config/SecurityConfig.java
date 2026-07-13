package MoaMoa.example.HealthAssistant.config; // 본인의 패키지명으로 첫 줄을 맞춰주세요!

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable()) // 로컬 테스트를 위해 CSRF 방어 잠시 해제
                .headers(headers -> headers.frameOptions(frame -> frame.disable())) // H2 DB 콘솔 화면을 보기 위한 설정
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/**", "/h2-console/**",
                                "/swagger-ui/**", "/swagger-ui.html",
                                "/v3/api-docs/**").permitAll() // API, DB콘솔, Swagger UI 누구나 접근 가능
                        .anyRequest().authenticated()
                );

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowCredentials(true);
        // 웹 관리자 페이지가 사용할 포트와 모바일 앱 접근 모두 허용
        config.setAllowedOriginPatterns(List.of(
                "http://localhost:3000", // React/Next.js 기본 포트
                "http://localhost:5173", // Vite 기본 포트
                "*" // 모바일 앱 및 기타 허용
        ));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        // API 주소 분리 체계에 맞춰서 적용
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}