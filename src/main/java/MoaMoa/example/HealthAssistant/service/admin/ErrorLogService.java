package MoaMoa.example.HealthAssistant.service.admin;

import MoaMoa.example.HealthAssistant.dto.admin.ErrorLogDto;
import MoaMoa.example.HealthAssistant.entity.admin.ErrorLog;
import MoaMoa.example.HealthAssistant.repository.ErrorLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 에러 로그 집중 관리 서비스
 * GlobalExceptionHandler에서 호출하여 에러를 DB에 저장하고,
 * Admin API에서 조회/관리할 수 있게 합니다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ErrorLogService {

    private final ErrorLogRepository errorLogRepository;

    // ────────────────────────────────────────────
    // 에러 저장 (GlobalExceptionHandler에서 호출)
    // ────────────────────────────────────────────

    /**
     * 예외 정보를 ErrorLog 테이블에 저장합니다.
     */
    @Transactional
    public void saveErrorLog(Exception ex, HttpServletRequest request, String userEmail) {
        try {
            String errorCode = classifyErrorCode(ex);
            String severity = classifySeverity(ex);
            String stackTrace = getStackTraceString(ex, 3000);

            ErrorLog errorLog = ErrorLog.builder()
                    .errorCode(errorCode)
                    .errorType(ex.getClass().getSimpleName())
                    .message(ex.getMessage() != null ? ex.getMessage() : "No message")
                    .stackTrace(stackTrace)
                    .requestMethod(request != null ? request.getMethod() : "UNKNOWN")
                    .requestPath(request != null ? request.getRequestURI() : "UNKNOWN")
                    .requestIp(request != null ? getClientIp(request) : "UNKNOWN")
                    .userAgent(request != null ? request.getHeader("User-Agent") : null)
                    .userEmail(userEmail)
                    .severity(severity)
                    .status("NEW")
                    .build();

            errorLogRepository.save(errorLog);
            log.info("에러 로그 저장 완료: [{}] {} - {}", severity, errorCode, ex.getMessage());
        } catch (Exception saveEx) {
            // 에러 로그 저장 자체가 실패해도 원본 요청에 영향을 주지 않도록 예외를 삼킴
            log.error("에러 로그 저장 실패: {}", saveEx.getMessage());
        }
    }

    /**
     * 클라이언트(프론트엔드 로그인 실패 등)에서 전달된 에러를 ErrorLog 테이블에 저장합니다.
     */
    @Transactional
    public void saveClientErrorLog(String errorCode, String message, String userEmail, String requestPath, HttpServletRequest request) {
        try {
            ErrorLog errorLog = ErrorLog.builder()
                    .errorCode(errorCode != null && !errorCode.isBlank() ? errorCode : "AUTH_FAIL")
                    .errorType("ClientAuthError")
                    .message(message != null ? message : "Client login failure")
                    .stackTrace("Client-side error: " + message)
                    .requestMethod(request != null ? request.getMethod() : "POST")
                    .requestPath(requestPath != null && !requestPath.isBlank() ? requestPath : "/api/auth/login")
                    .requestIp(request != null ? getClientIp(request) : "UNKNOWN")
                    .userAgent(request != null ? request.getHeader("User-Agent") : null)
                    .userEmail(userEmail)
                    .severity("MEDIUM")
                    .status("NEW")
                    .build();

            errorLogRepository.save(errorLog);
            log.info("클라이언트 에러 로그 저장 완료: [{}] {} - user: {}", "MEDIUM", errorCode, userEmail);
        } catch (Exception saveEx) {
            log.error("클라이언트 에러 로그 저장 실패: {}", saveEx.getMessage());
        }
    }

    // ────────────────────────────────────────────
    // 어드민 API: 조회
    // ────────────────────────────────────────────

    /**
     * 에러 목록 조회 (필터링 + 페이징)
     */
    @Transactional(readOnly = true)
    public Page<ErrorLogDto> getErrorLogs(String severity, String status, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);

        Page<ErrorLog> errorLogs;
        if (severity != null && status != null) {
            errorLogs = errorLogRepository.findBySeverityAndStatusOrderByCreatedAtDesc(severity, status, pageable);
        } else if (severity != null) {
            errorLogs = errorLogRepository.findBySeverityOrderByCreatedAtDesc(severity, pageable);
        } else if (status != null) {
            errorLogs = errorLogRepository.findByStatusOrderByCreatedAtDesc(status, pageable);
        } else {
            errorLogs = errorLogRepository.findAllByOrderByCreatedAtDesc(pageable);
        }

        return errorLogs.map(this::toDto);
    }

    /**
     * 에러 상세 조회
     */
    @Transactional(readOnly = true)
    public ErrorLogDto getErrorLogDetail(Long errorId) {
        ErrorLog errorLog = errorLogRepository.findById(errorId)
                .orElseThrow(() -> new IllegalArgumentException("해당 에러 로그를 찾을 수 없습니다: " + errorId));
        return toDto(errorLog);
    }

    // ────────────────────────────────────────────
    // 어드민 API: 상태 관리
    // ────────────────────────────────────────────

    /**
     * 에러 상태 변경 (NEW → INVESTIGATING → RESOLVED)
     */
    @Transactional
    public ErrorLogDto updateStatus(Long errorId, String newStatus) {
        ErrorLog errorLog = errorLogRepository.findById(errorId)
                .orElseThrow(() -> new IllegalArgumentException("해당 에러 로그를 찾을 수 없습니다: " + errorId));

        errorLog.setStatus(newStatus);
        if ("RESOLVED".equals(newStatus)) {
            errorLog.setResolvedAt(LocalDateTime.now());
        }

        return toDto(errorLogRepository.save(errorLog));
    }

    /**
     * 담당자 배정
     */
    @Transactional
    public ErrorLogDto assignTo(Long errorId, String assigneeEmail) {
        ErrorLog errorLog = errorLogRepository.findById(errorId)
                .orElseThrow(() -> new IllegalArgumentException("해당 에러 로그를 찾을 수 없습니다: " + errorId));

        errorLog.setAssignedTo(assigneeEmail);
        if ("NEW".equals(errorLog.getStatus())) {
            errorLog.setStatus("INVESTIGATING");
        }

        return toDto(errorLogRepository.save(errorLog));
    }

    /**
     * 메모 업데이트
     */
    @Transactional
    public ErrorLogDto updateMemo(Long errorId, String memo) {
        ErrorLog errorLog = errorLogRepository.findById(errorId)
                .orElseThrow(() -> new IllegalArgumentException("해당 에러 로그를 찾을 수 없습니다: " + errorId));
        errorLog.setMemo(memo);
        return toDto(errorLogRepository.save(errorLog));
    }

    // ────────────────────────────────────────────
    // 통계 API
    // ────────────────────────────────────────────

    /**
     * 에러 통계 (최근 7일 기준)
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getErrorStats() {
        LocalDateTime since = LocalDateTime.now().minusDays(7);
        Map<String, Object> stats = new LinkedHashMap<>();

        // 심각도별 집계
        Map<String, Long> bySeverity = new LinkedHashMap<>();
        for (Object[] row : errorLogRepository.countBySeveritySince(since)) {
            bySeverity.put((String) row[0], (Long) row[1]);
        }
        stats.put("bySeverity", bySeverity);
        stats.put("severityCounts", bySeverity);

        // 에러코드별 집계
        Map<String, Long> byCode = new LinkedHashMap<>();
        for (Object[] row : errorLogRepository.countByErrorCodeSince(since)) {
            byCode.put((String) row[0], (Long) row[1]);
        }
        stats.put("byErrorCode", byCode);
        stats.put("errorCodeCounts", byCode);

        // 미해결 건수
        long unresolved = errorLogRepository.countByStatusNot("RESOLVED");
        stats.put("unresolvedCount", unresolved);
        stats.put("totalUnresolved", unresolved);

        return stats;
    }

    // ────────────────────────────────────────────
    // 내부 헬퍼 메서드
    // ────────────────────────────────────────────

    /**
     * 예외 클래스에 따른 에러 코드 분류
     */
    private String classifyErrorCode(Exception ex) {
        String className = ex.getClass().getSimpleName();
        return switch (className) {
            case "AccessDeniedException", "AuthenticationCredentialsNotFoundException",
                 "AuthenticationException" -> "AUTH_FAIL";
            case "DataAccessException", "SQLException", "DataIntegrityViolationException" -> "DB_ERROR";
            case "HttpClientErrorException", "RestClientException", "ConnectException",
                 "SocketTimeoutException" -> "API_TIMEOUT";
            case "MethodArgumentNotValidException", "ConstraintViolationException",
                 "IllegalArgumentException" -> "VALIDATION_ERROR";
            default -> "INTERNAL_ERROR";
        };
    }

    /**
     * 예외 클래스에 따른 심각도 자동 분류
     */
    private String classifySeverity(Exception ex) {
        if (ex instanceof org.springframework.dao.DataAccessException
                || ex instanceof java.sql.SQLException) {
            return "CRITICAL";
        }
        if (ex instanceof AccessDeniedException
                || ex instanceof AuthenticationCredentialsNotFoundException) {
            return "HIGH";
        }
        if (ex instanceof org.springframework.web.client.RestClientException
                || ex instanceof java.net.ConnectException) {
            return "MEDIUM";
        }
        return "LOW";
    }

    /**
     * 스택 트레이스를 문자열로 변환 (maxLength까지만)
     */
    private String getStackTraceString(Exception ex, int maxLength) {
        StringWriter sw = new StringWriter();
        ex.printStackTrace(new PrintWriter(sw));
        String trace = sw.toString();
        return trace.length() > maxLength ? trace.substring(0, maxLength) : trace;
    }

    /**
     * 프록시/로드밸런서 뒤의 실제 클라이언트 IP 추출
     */
    private String getClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isEmpty()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private ErrorLogDto toDto(ErrorLog e) {
        return ErrorLogDto.builder()
                .errorId(e.getErrorId())
                .errorCode(e.getErrorCode())
                .errorType(e.getErrorType())
                .message(e.getMessage())
                .stackTrace(e.getStackTrace())
                .requestMethod(e.getRequestMethod())
                .requestPath(e.getRequestPath())
                .requestIp(e.getRequestIp())
                .userAgent(e.getUserAgent())
                .userEmail(e.getUserEmail())
                .severity(e.getSeverity())
                .status(e.getStatus())
                .assignedTo(e.getAssignedTo())
                .memo(e.getMemo())
                .resolvedAt(e.getResolvedAt())
                .createdAt(e.getCreatedAt())
                .build();
    }
}
