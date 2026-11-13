package MoaMoa.example.HealthAssistant.config;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSelector;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.ConfigurableJWTProcessor;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Cognito 장애에 대한 JWT 검증 회복탄력성(Resilience) 설정.
 *
 * <ol>
 *   <li>기동 의존성 제거: issuer-uri 기반 OIDC Discovery를 사용하지 않고 로컬 문자열로 iss를 검증한다.</li>
 *   <li>24시간 JWKS 인메모리 캐싱: Cognito JWKS 엔드포인트를 매 요청 호출하지 않고 24시간 TTL로 재사용한다.</li>
 *   <li>오프라인 폴백 스냅샷: 캐시 만료 후 Cognito 장애 시에도 마지막 정상 JWKS(또는 내장 백업본)로 기존 사용자 토큰을 검증한다.</li>
 * </ol>
 */
@Slf4j
@Configuration
public class ResilientCognitoJwtConfig {

    @Value("${app.cognito.issuer-uri:https://cognito-idp.ap-northeast-2.amazonaws.com/ap-northeast-2_kdYsXOXmR}")
    private String issuerUri = "https://cognito-idp.ap-northeast-2.amazonaws.com/ap-northeast-2_kdYsXOXmR";

    @Value("${app.cognito.jwk-set-uri:https://cognito-idp.ap-northeast-2.amazonaws.com/ap-northeast-2_kdYsXOXmR/.well-known/jwks.json}")
    private String jwkSetUri = "https://cognito-idp.ap-northeast-2.amazonaws.com/ap-northeast-2_kdYsXOXmR/.well-known/jwks.json";

    @Value("${app.cognito.jwks-cache-ttl-hours:24}")
    private long cacheTtlHours = 24L;

    @Value("${app.cognito.jwks-fallback-resource:classpath:cognito-jwks-fallback.json}")
    private String fallbackResourceLocation = "classpath:cognito-jwks-fallback.json";

    @Bean
    public JwtDecoder jwtDecoder(ResourceLoader resourceLoader) {
        JWKSet fallbackJwkSet = loadFallbackJwkSet(resourceLoader, fallbackResourceLocation);
        CachingFallbackJwkSource jwkSource = new CachingFallbackJwkSource(
                jwkSetUri,
                Duration.ofHours(cacheTtlHours),
                Duration.ofSeconds(3),
                fallbackJwkSet
        );
        return buildJwtDecoder(issuerUri, jwkSource);
    }

    /**
     * 테스트 및 커스텀 JWKS/Issuer 주입을 위한 JwtDecoder 팩토리.
     */
    public static NimbusJwtDecoder buildJwtDecoder(String issuerUri, JWKSource<SecurityContext> jwkSource) {
        ConfigurableJWTProcessor<SecurityContext> jwtProcessor = new DefaultJWTProcessor<>();
        jwtProcessor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, jwkSource));

        NimbusJwtDecoder decoder = new NimbusJwtDecoder(jwtProcessor);
        OAuth2TokenValidator<Jwt> validator = JwtValidators.createDefaultWithIssuer(issuerUri);
        decoder.setJwtValidator(validator);
        return decoder;
    }

    static JWKSet loadFallbackJwkSet(ResourceLoader resourceLoader, String location) {
        if (resourceLoader == null || location == null || location.isBlank()) {
            return new JWKSet();
        }
        try {
            Resource resource = resourceLoader.getResource(location);
            if (!resource.exists()) {
                log.warn("[COGNITO_JWKS_INIT] 폴백 JWKS 리소스를 찾을 수 없습니다: {}", location);
                return new JWKSet();
            }
            try (InputStream is = resource.getInputStream()) {
                String json = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                JWKSet parsed = JWKSet.parse(json);
                log.info("[COGNITO_JWKS_INIT] 오프라인 폴백 JWKS 키 {}건 로드 완료", parsed.getKeys().size());
                return parsed;
            }
        } catch (Exception e) {
            log.warn("[COGNITO_JWKS_INIT] 폴백 JWKS 로드 실패 — 빈 키셋으로 초기화: {}", e.getMessage());
            return new JWKSet();
        }
    }

    /**
     * 24시간 TTL 인메모리 캐시 + 오프라인 폴백을 지원하는 JWKSource 구현체.
     */
    @Slf4j
    public static class CachingFallbackJwkSource implements JWKSource<SecurityContext> {

        private static final Duration KEY_ROTATION_RETRY_COOLDOWN = Duration.ofSeconds(60);

        private final String jwkSetUri;
        private final Duration cacheTtl;
        private final Duration httpTimeout;
        private final HttpClient httpClient;
        private final ReentrantLock refreshLock = new ReentrantLock();
        private final AtomicInteger liveFetchCount = new AtomicInteger(0);

        private volatile JWKSet cachedJwkSet;
        private volatile Instant lastRefreshedAt;
        private volatile Instant lastAttemptedAt = Instant.EPOCH;
        private volatile boolean usingFallback;

        public CachingFallbackJwkSource(
                String jwkSetUri,
                Duration cacheTtl,
                Duration httpTimeout,
                JWKSet initialFallbackJwkSet
        ) {
            this.jwkSetUri = jwkSetUri;
            this.cacheTtl = cacheTtl;
            this.httpTimeout = httpTimeout;
            this.httpClient = HttpClient.newBuilder()
                    .connectTimeout(httpTimeout)
                    .build();
            this.cachedJwkSet = initialFallbackJwkSet != null ? initialFallbackJwkSet : new JWKSet();
            this.lastRefreshedAt = Instant.EPOCH;
            this.usingFallback = !this.cachedJwkSet.getKeys().isEmpty();
        }

        @Override
        public List<JWK> get(JWKSelector jwkSelector, SecurityContext context) throws KeySourceException {
            Instant now = Instant.now();
            List<JWK> selected = jwkSelector.select(cachedJwkSet);

            boolean cooldownPassed = now.isAfter(lastAttemptedAt.plus(KEY_ROTATION_RETRY_COOLDOWN));
            boolean cacheExpired = now.isAfter(lastRefreshedAt.plus(cacheTtl));
            boolean missingKeyForToken = selected.isEmpty();

            if (cooldownPassed && (cacheExpired || missingKeyForToken)) {
                refreshIfNeeded(missingKeyForToken);
                selected = jwkSelector.select(cachedJwkSet);
            }
            return selected;
        }

        private void refreshIfNeeded(boolean forceForUnknownKid) {
            refreshLock.lock();
            try {
                Instant now = Instant.now();
                boolean cooldownPassed = now.isAfter(lastAttemptedAt.plus(KEY_ROTATION_RETRY_COOLDOWN));
                boolean stillExpired = now.isAfter(lastRefreshedAt.plus(cacheTtl));

                if (!cooldownPassed || (!stillExpired && !forceForUnknownKid)) {
                    return;
                }
                lastAttemptedAt = now;
                try {
                    HttpRequest request = HttpRequest.newBuilder()
                            .uri(URI.create(jwkSetUri))
                            .timeout(httpTimeout)
                            .GET()
                            .build();
                    HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                    if (response.statusCode() >= 200 && response.statusCode() < 300) {
                        JWKSet fetched = JWKSet.parse(response.body());
                        if (!fetched.getKeys().isEmpty()) {
                            this.cachedJwkSet = fetched;
                            this.lastRefreshedAt = Instant.now();
                            this.usingFallback = false;
                            liveFetchCount.incrementAndGet();
                            log.info("[COGNITO_JWKS_REFRESH] Cognito JWKS 갱신 완료 (keys={}, cacheTtlHours={})",
                                    fetched.getKeys().size(), cacheTtl.toHours());
                            return;
                        }
                    }
                    this.usingFallback = true;
                    log.warn("[COGNITO_JWKS_FALLBACK] 비정상 HTTP 상태 코드({}) — 기존 캐시/백업 JWKS 유지", response.statusCode());
                } catch (Exception ex) {
                    this.usingFallback = true;
                    String reason = ex.getClass().getSimpleName() + (ex.getMessage() != null ? ": " + ex.getMessage() : "");
                    log.warn("[COGNITO_JWKS_FALLBACK] Cognito JWKS 조회 실패({}) — 기존 캐시/백업 JWKS(keys={})로 검증 지속",
                            reason, cachedJwkSet.getKeys().size());
                }
            } finally {
                refreshLock.unlock();
            }
        }

        public int getLiveFetchCount() {
            return liveFetchCount.get();
        }

        public boolean isUsingFallback() {
            return usingFallback;
        }
    }
}
