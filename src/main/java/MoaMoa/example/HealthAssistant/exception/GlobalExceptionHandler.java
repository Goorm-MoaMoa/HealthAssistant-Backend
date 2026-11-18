package MoaMoa.example.HealthAssistant.exception;

import MoaMoa.example.HealthAssistant.dto.ErrorResponseDto;
import MoaMoa.example.HealthAssistant.service.admin.ErrorLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.CognitoIdentityProviderException;

import java.sql.SQLTransientConnectionException;

/**
 * 전역 예외 처리기 (Global Exception Handler)
 *
 * 모든 Controller에서 발생하는 예외를 가로채서:
 * 1. ErrorLogService를 통해 DB에 에러 로그 자동 저장
 * 2. 클라이언트에 통일된 에러 응답 반환
 *
 * 이를 통해 보안 위협(해킹 시도)이나 시스템 장애를 집중 모니터링할 수 있습니다.
 */
@Slf4j
@ControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final ErrorLogService errorLogService;

    /** Invalid path/query types are client input errors, not server failures. */
    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponseDto> handleTypeMismatch(
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest()
                .body(ErrorResponseDto.of(400, "VALIDATION_ERROR", "요청 항목의 형식이 올바르지 않습니다."));
    }

    /**
     * 인증 실패 (401) — 보안 위협 모니터링의 핵심
     */
    @ExceptionHandler(AuthenticationCredentialsNotFoundException.class)
    public ResponseEntity<ErrorResponseDto> handleAuthenticationException(
            AuthenticationCredentialsNotFoundException ex, HttpServletRequest request) {

        errorLogService.saveErrorLog(ex, request, getCurrentUserEmail());
        log.warn("[AUTH_FAIL] {} {} from {}", request.getMethod(), request.getRequestURI(), getClientIp(request));

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ErrorResponseDto.of(HttpStatus.UNAUTHORIZED.value(), "AUTH_FAIL", "인증이 필요합니다."));
    }

    /**
     * 권한 부족 (403) — 권한 상승 공격 탐지
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponseDto> handleAccessDeniedException(
            AccessDeniedException ex, HttpServletRequest request) {

        errorLogService.saveErrorLog(ex, request, getCurrentUserEmail());
        log.warn("[ACCESS_DENIED] {} {} by {}", request.getMethod(), request.getRequestURI(), getCurrentUserEmail());

        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorResponseDto.of(HttpStatus.FORBIDDEN.value(), "ACCESS_DENIED", "접근 권한이 없습니다."));
    }

    /**
     * 유효성 검증 실패 (400) — 잘못된 입력값
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponseDto> handleValidationException(
            MethodArgumentNotValidException ex, HttpServletRequest request) {

        errorLogService.saveErrorLog(ex, request, getCurrentUserEmail());

        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .reduce((a, b) -> a + ", " + b)
                .orElse("유효성 검증 실패");

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponseDto.of(HttpStatus.BAD_REQUEST.value(), "VALIDATION_ERROR", message));
    }

    /**
     * 비즈니스 로직 오류 (400) — IllegalArgumentException
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponseDto> handleIllegalArgumentException(
            IllegalArgumentException ex, HttpServletRequest request) {

        errorLogService.saveErrorLog(ex, request, getCurrentUserEmail());

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponseDto.of(HttpStatus.BAD_REQUEST.value(), "VALIDATION_ERROR", ex.getMessage()));
    }

    /**
     * 비즈니스 상태 충돌 (409) — ConflictException
     */
    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ErrorResponseDto> handleConflictException(
            ConflictException ex, HttpServletRequest request) {

        errorLogService.saveErrorLog(ex, request, getCurrentUserEmail());

        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorResponseDto.of(HttpStatus.CONFLICT.value(), "CONFLICT", ex.getMessage()));
    }

    /**
     * DB 커넥션 풀 고갈/획득 타임아웃 격리 (503) — 추가 DB 로깅 없이 즉시 반환해 2차 지연 차단
     */
    @ExceptionHandler({CannotGetJdbcConnectionException.class, SQLTransientConnectionException.class})
    public ResponseEntity<ErrorResponseDto> handleDbPoolExhausted(
            Exception ex, HttpServletRequest request) {

        log.error("[DB_POOL_EXHAUSTED] {} {} — {}", request.getMethod(), request.getRequestURI(), ex.getMessage());

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorResponseDto.of(HttpStatus.SERVICE_UNAVAILABLE.value(), "DB_POOL_EXHAUSTED",
                        "일시적으로 요청이 집중되어 데이터베이스 연결이 지연되고 있습니다. 잠시 후 다시 시도해 주세요."));
    }

    /**
     * DB 관련 에러 (500) — CRITICAL 레벨, 즉시 대응 필요
     */
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ErrorResponseDto> handleDataAccessException(
            DataAccessException ex, HttpServletRequest request) {

        errorLogService.saveErrorLog(ex, request, getCurrentUserEmail());
        log.error("[DB_ERROR] {} — {}", request.getRequestURI(), ex.getMostSpecificCause().getMessage());

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponseDto.of(HttpStatus.INTERNAL_SERVER_ERROR.value(), "DB_ERROR",
                        "데이터베이스 처리 중 오류가 발생했습니다."));
    }

    /**
     * 외부 API 통신 에러 (502) — 분석 서버 등 외부 서비스 장애
     */
    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<ErrorResponseDto> handleRestClientException(
            RestClientException ex, HttpServletRequest request) {

        errorLogService.saveErrorLog(ex, request, getCurrentUserEmail());
        log.error("[API_TIMEOUT] 외부 서비스 통신 실패 — {}", ex.getMessage());

        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(ErrorResponseDto.of(HttpStatus.BAD_GATEWAY.value(), "API_TIMEOUT",
                        "외부 서비스 통신에 실패했습니다. 잠시 후 다시 시도해 주세요."));
    }

    /**
     * 외부 AWS Cognito SDK 장애 격리 (503 / 400) — 가입/관리자 생성 장애가 기존 서비스로 전파되지 않도록 격리
     */
    @ExceptionHandler(SdkException.class)
    public ResponseEntity<ErrorResponseDto> handleCognitoSdkException(
            SdkException ex, HttpServletRequest request) {

        errorLogService.saveErrorLog(ex, request, getCurrentUserEmail());

        boolean isCognitoUnavailable = ex instanceof SdkClientException
                || (ex instanceof CognitoIdentityProviderException cip && cip.statusCode() >= 500);

        if (isCognitoUnavailable) {
            log.error("[COGNITO_UNAVAILABLE] {} {} — {}", request.getMethod(), request.getRequestURI(), ex.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ErrorResponseDto.of(HttpStatus.SERVICE_UNAVAILABLE.value(), "COGNITO_UNAVAILABLE",
                            "인증 서버(AWS Cognito) 일시 장애로 신규 가입 및 계정 변경 요청을 처리할 수 없습니다. 잠시 후 다시 시도해 주세요."));
        }

        String detail = ex instanceof CognitoIdentityProviderException cip && cip.awsErrorDetails() != null
                ? cip.awsErrorDetails().errorMessage()
                : ex.getMessage();
        log.warn("[COGNITO_REQUEST_ERROR] {} {} — {}", request.getMethod(), request.getRequestURI(), detail);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponseDto.of(HttpStatus.BAD_REQUEST.value(), "COGNITO_REQUEST_ERROR",
                        "인증 요청 처리 중 오류가 발생했습니다: " + detail));
    }

    /**
     * 존재하지 않는 리소스 요청 (404) — 비활성화된 문서 경로 포함
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponseDto> handleNoResourceFoundException(
            NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorResponseDto.of(HttpStatus.NOT_FOUND.value(), "NOT_FOUND",
                        "요청한 리소스를 찾을 수 없습니다."));
    }

    /**
     * 기타 모든 예외 (500) — 예상치 못한 시스템 오류
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponseDto> handleGeneralException(
            Exception ex, HttpServletRequest request) {

        errorLogService.saveErrorLog(ex, request, getCurrentUserEmail());
        log.error("[INTERNAL_ERROR] {} {} — {}", request.getMethod(), request.getRequestURI(), ex.getMessage(), ex);

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponseDto.of(HttpStatus.INTERNAL_SERVER_ERROR.value(), "INTERNAL_ERROR",
                        "서버 내부 오류가 발생했습니다."));
    }

    // ── 헬퍼 메서드 ──

    /**
     * 현재 인증된 사용자의 이메일 추출
     */
    private String getCurrentUserEmail() {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
                return jwt.getClaim("email");
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * 실제 클라이언트 IP 추출 (ALB/프록시 고려)
     */
    private String getClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isEmpty()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
