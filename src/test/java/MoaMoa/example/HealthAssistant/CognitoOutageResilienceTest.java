package MoaMoa.example.HealthAssistant;

import MoaMoa.example.HealthAssistant.config.AwsConfig;
import MoaMoa.example.HealthAssistant.config.ResilientCognitoJwtConfig;
import MoaMoa.example.HealthAssistant.config.ResilientCognitoJwtConfig.CachingFallbackJwkSource;
import MoaMoa.example.HealthAssistant.dto.ErrorResponseDto;
import MoaMoa.example.HealthAssistant.exception.GlobalExceptionHandler;
import MoaMoa.example.HealthAssistant.service.admin.ErrorLogService;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.CognitoIdentityProviderException;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class CognitoOutageResilienceTest {

    private static final String ISSUER = "https://cognito-idp.ap-northeast-2.amazonaws.com/ap-northeast-2_kdYsXOXmR";

    private String signToken(RSAKey rsaKey, String kid, String issuer, Instant exp) throws Exception {
        SignedJWT signedJWT = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(kid).build(),
                new JWTClaimsSet.Builder()
                        .subject("user-sub-existing-001")
                        .issuer(issuer)
                        .expirationTime(Date.from(exp))
                        .issueTime(Date.from(Instant.now()))
                        .claim("email", "existing-user@moamoa.test")
                        .build()
        );
        signedJWT.sign(new RSASSASigner(rsaKey));
        return signedJWT.serialize();
    }

    @Test
    void bundledFallbackSnapshotShouldLoadLiveCognitoPublicKeys() {
        DefaultResourceLoader loader = new DefaultResourceLoader();
        JWKSet loaded = ResilientCognitoJwtConfig.buildJwtDecoder(
                ISSUER,
                new CachingFallbackJwkSource(
                        "http://127.0.0.1:59999/unreachable/.well-known/jwks.json",
                        Duration.ofHours(24),
                        Duration.ofSeconds(1),
                        null
                )
        ) != null ? loadBundledKeys(loader) : null;
        assertNotNull(loaded);
        assertEquals(2, loaded.getKeys().size(), "내장 cognito-jwks-fallback.json에 실 Cognito 공개키 2건이 포함되어야 함");

        ResilientCognitoJwtConfig config = new ResilientCognitoJwtConfig();
        JwtDecoder decoder = config.jwtDecoder(loader);
        assertNotNull(decoder, "오프라인 환경에서도 JwtDecoder 빈이 즉시 생성되어야 함");
    }

    private JWKSet loadBundledKeys(DefaultResourceLoader loader) {
        try {
            var res = loader.getResource("classpath:cognito-jwks-fallback.json");
            return JWKSet.load(res.getInputStream());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void shouldVerifyExistingUserJwtUsingFallbackWhenCognitoIsCompletelyUnreachable() throws Exception {
        System.out.println("======================================================================");
        System.out.println("[SCENARIO-68 AFTER] Cognito Outage Resilience Verification");
        System.out.println("======================================================================");

        RSAKey rsaKey = new RSAKeyGenerator(2048).keyID("fallback-kid-1").generate();
        JWKSet fallbackSet = new JWKSet(rsaKey.toPublicJWK());

        CachingFallbackJwkSource jwkSource = new CachingFallbackJwkSource(
                "http://127.0.0.1:59999/ap-northeast-2_kdYsXOXmR/.well-known/jwks.json",
                Duration.ofHours(24),
                Duration.ofSeconds(1),
                fallbackSet
        );
        JwtDecoder decoder = ResilientCognitoJwtConfig.buildJwtDecoder(ISSUER, jwkSource);

        String validJwt = signToken(rsaKey, "fallback-kid-1", ISSUER, Instant.now().plusSeconds(3600));
        Jwt decoded = decoder.decode(validJwt);

        assertEquals("user-sub-existing-001", decoded.getSubject());
        assertTrue(jwkSource.isUsingFallback());
        System.out.println("[PASS 1] Unreachable Cognito + Offline Fallback -> Valid JWT accepted (sub=" + decoded.getSubject() + ")");

        // Tampered / Expired JWT must still be rejected strictly
        String expiredJwt = signToken(rsaKey, "fallback-kid-1", ISSUER, Instant.now().minusSeconds(120));
        assertThrows(JwtException.class, () -> decoder.decode(expiredJwt));
        RSAKey attackerKey = new RSAKeyGenerator(2048).keyID("fallback-kid-1").generate();
        String forgedJwt = signToken(attackerKey, "fallback-kid-1", ISSUER, Instant.now().plusSeconds(3600));
        assertThrows(JwtException.class, () -> decoder.decode(forgedJwt));
        System.out.println("[PASS 2] Expired & Forged JWT strictly rejected (JwtException raised)");
    }

    @Test
    void shouldCacheJwksFor24HoursAndSurviveSubsequentCognitoShutdown() throws Exception {
        RSAKey rsaKey = new RSAKeyGenerator(2048).keyID("cached-kid-1").generate();
        byte[] jwksBytes = new JWKSet(rsaKey.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        AtomicInteger serverHits = new AtomicInteger(0);

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/jwks.json", exchange -> {
            serverHits.incrementAndGet();
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, jwksBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(jwksBytes);
            }
        });
        server.start();

        CachingFallbackJwkSource jwkSource = new CachingFallbackJwkSource(
                "http://127.0.0.1:" + server.getAddress().getPort() + "/jwks.json",
                Duration.ofHours(24),
                Duration.ofSeconds(2),
                new JWKSet()
        );
        JwtDecoder decoder = ResilientCognitoJwtConfig.buildJwtDecoder(ISSUER, jwkSource);
        String validJwt = signToken(rsaKey, "cached-kid-1", ISSUER, Instant.now().plusSeconds(3600));

        // First 3 requests while Cognito is healthy -> fetches JWKS once and caches for 24h
        for (int i = 0; i < 3; i++) {
            assertEquals("user-sub-existing-001", decoder.decode(validJwt).getSubject());
        }
        assertEquals(1, serverHits.get(), "24시간 캐싱으로 최초 1회만 JWKS 엔드포인트를 조회해야 함");

        // Now simulate sudden Cognito outage by stopping server completely
        server.stop(0);

        // Next 3 requests continue succeeding from in-memory 24h cache with zero failures
        for (int i = 0; i < 3; i++) {
            assertEquals("user-sub-existing-001", decoder.decode(validJwt).getSubject());
        }
        assertEquals(1, serverHits.get());
        System.out.println("[PASS 3] 24h JWKS Cache verified (6 valid JWT decodes -> Cognito HTTP hits=1, survived mid-run shutdown)");
    }

    @Test
    void shouldApplyShortTimeoutsAndIsolateCognitoSdkFailureAs503() {
        AwsConfig awsConfig = new AwsConfig();
        try (CognitoIdentityProviderClient client = awsConfig.cognitoIdentityProviderClient()) {
            var override = client.serviceClientConfiguration().overrideConfiguration();
            assertEquals(Duration.ofSeconds(3), override.apiCallTimeout().orElse(null));
            assertEquals(Duration.ofSeconds(2), override.apiCallAttemptTimeout().orElse(null));
            System.out.println("[PASS 4] AwsConfig timeouts verified (apiCallTimeout=PT3S, apiCallAttemptTimeout=PT2S)");
        }

        GlobalExceptionHandler handler = new GlobalExceptionHandler(mock(ErrorLogService.class));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/signup");

        ResponseEntity<ErrorResponseDto> timeoutResp = handler.handleCognitoSdkException(
                SdkClientException.create("Unable to execute HTTP request: Read timed out"), request);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, timeoutResp.getStatusCode());
        assertNotNull(timeoutResp.getBody());
        assertEquals("COGNITO_UNAVAILABLE", timeoutResp.getBody().getError());

        ResponseEntity<ErrorResponseDto> cognito5xxResp = handler.handleCognitoSdkException(
                CognitoIdentityProviderException.builder().statusCode(503).message("Service Unavailable").build(), request);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, cognito5xxResp.getStatusCode());
        assertNotNull(cognito5xxResp.getBody());
        assertEquals("COGNITO_UNAVAILABLE", cognito5xxResp.getBody().getError());

        System.out.println("[PASS 5] Signup/Admin Cognito failure isolated as HTTP 503 (code=COGNITO_UNAVAILABLE)");
        System.out.println("======================================================================");
    }
}
