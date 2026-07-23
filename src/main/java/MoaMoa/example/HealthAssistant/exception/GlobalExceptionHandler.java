package MoaMoa.example.HealthAssistant.exception;

import MoaMoa.example.HealthAssistant.dto.ErrorResponseDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.InvalidPasswordException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UsernameExistsException;

import java.util.HashMap;
import java.util.Map;

/**
 * 전역 예외 처리 핸들러
 * 백엔드에서 발생하는 모든 예외를 가로채서 프론트엔드에게 일관된 JSON 에러 응답을 보내줍니다.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // ──────────────────────────────────────────────
    // 1. 비즈니스 로직 예외 (400 Bad Request)
    // ──────────────────────────────────────────────

    /**
     * 잘못된 요청 파라미터나 데이터를 찾을 수 없는 경우
     * 예: "오늘 측정된 웨어러블 데이터가 없습니다", "해당 유저를 찾을 수 없습니다"
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponseDto> handleIllegalArgument(IllegalArgumentException e) {
        log.warn("[400] 잘못된 요청: {}", e.getMessage());
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponseDto.of(400, "Bad Request", e.getMessage()));
    }

    // ──────────────────────────────────────────────
    // 2. 유효성 검증 실패 예외 (400 Bad Request)
    // ──────────────────────────────────────────────

    /**
     * @Valid 어노테이션에 의한 필드 유효성 검증 실패
     * 예: 이메일 형식이 틀림, 필수 필드 누락
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponseDto> handleValidationException(MethodArgumentNotValidException e) {
        Map<String, String> fieldErrors = new HashMap<>();
        e.getBindingResult().getFieldErrors().forEach(error ->
                fieldErrors.put(error.getField(), error.getDefaultMessage())
        );

        log.warn("[400] 유효성 검증 실패: {}", fieldErrors);
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponseDto.ofValidation(400, "입력값을 확인해 주세요.", fieldErrors));
    }

    // ──────────────────────────────────────────────
    // 3. 중복 데이터 예외 (409 Conflict)
    // ──────────────────────────────────────────────

    /**
     * 같은 날짜에 인바디 데이터가 이미 존재하는 경우 등
     * 프론트엔드가 409와 특정 메시지를 보고 "덮어쓰시겠습니까?" 모달을 띄우도록 유도
     */
    @ExceptionHandler(MoaMoa.example.HealthAssistant.exception.DuplicateRecordException.class)
    public ResponseEntity<ErrorResponseDto> handleDuplicateRecord(MoaMoa.example.HealthAssistant.exception.DuplicateRecordException e) {
        log.info("[409] 데이터 중복: {}", e.getMessage());
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ErrorResponseDto.of(409, "Conflict", e.getMessage()));
    }

    /**
     * DB 유니크 제약조건 위반 (이메일 중복 등)
     */
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponseDto> handleDataIntegrityViolation(org.springframework.dao.DataIntegrityViolationException e) {
        log.warn("[409] DB 데이터 제약조건 위반(중복): {}", e.getMessage());
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ErrorResponseDto.of(409, "Conflict", "이미 존재하는 데이터(이메일 등)입니다."));
    }

    // ──────────────────────────────────────────────
    // 4. AWS Cognito 관련 예외 (400/409)
    // ──────────────────────────────────────────────

    /**
     * Cognito 비밀번호 정책 위반
     * 예: 비밀번호가 너무 짧거나 특수문자 미포함
     */
    @ExceptionHandler(InvalidPasswordException.class)
    public ResponseEntity<ErrorResponseDto> handleInvalidPassword(InvalidPasswordException e) {
        log.warn("[400] Cognito 비밀번호 정책 위반: {}", e.getMessage());
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponseDto.of(400, "Invalid Password",
                        "비밀번호는 8자 이상이며 대소문자, 숫자, 특수문자를 포함해야 합니다."));
    }

    /**
     * Cognito 이메일 중복 가입 시도
     */
    @ExceptionHandler(UsernameExistsException.class)
    public ResponseEntity<ErrorResponseDto> handleUsernameExists(UsernameExistsException e) {
        log.warn("[409] 이메일 중복 가입 시도: {}", e.getMessage());
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ErrorResponseDto.of(409, "Conflict", "이미 가입된 이메일입니다."));
    }

    // ──────────────────────────────────────────────
    // 4. 권한 부족 예외 (403 Forbidden)
    // ──────────────────────────────────────────────

    /**
     * JWT 토큰은 유효하지만 해당 리소스에 접근 권한이 없는 경우
     * 예: 일반 유저가 /admin/** 경로에 접근 시도
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponseDto> handleAccessDenied(AccessDeniedException e) {
        log.warn("[403] 접근 권한 부족: {}", e.getMessage());
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(ErrorResponseDto.of(403, "Forbidden", "해당 리소스에 접근할 권한이 없습니다."));
    }

    // ──────────────────────────────────────────────
    // 5. 외부 서버 통신 실패 (503 Service Unavailable)
    // ──────────────────────────────────────────────

    /**
     * AI 분석 서버 등 외부 서버에 연결할 수 없는 경우
     */
    @ExceptionHandler(ResourceAccessException.class)
    public ResponseEntity<ErrorResponseDto> handleResourceAccess(ResourceAccessException e) {
        log.error("[503] 외부 서버 통신 실패: {}", e.getMessage());
        return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorResponseDto.of(503, "Service Unavailable",
                        "AI 분석 서버에 연결할 수 없습니다. 잠시 후 다시 시도해 주세요."));
    }

    // ──────────────────────────────────────────────
    // 6. 기타 예상치 못한 예외 (500 Internal Server Error)
    // ──────────────────────────────────────────────

    /**
     * 위에서 잡히지 않은 모든 런타임 예외 처리
     * 예: DB 연결 실패, NullPointerException 등
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponseDto> handleRuntimeException(RuntimeException e) {
        log.error("[500] 서버 내부 오류: {}", e.getMessage(), e);
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponseDto.of(500, "Internal Server Error",
                        "서버 내부 오류가 발생했습니다. 관리자에게 문의해 주세요."));
    }

    /**
     * 최후의 방어선: Exception 전체 처리
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponseDto> handleException(Exception e) {
        log.error("[500] 예상치 못한 오류: {}", e.getMessage(), e);
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponseDto.of(500, "Internal Server Error",
                        "알 수 없는 오류가 발생했습니다. 관리자에게 문의해 주세요."));
    }
}
