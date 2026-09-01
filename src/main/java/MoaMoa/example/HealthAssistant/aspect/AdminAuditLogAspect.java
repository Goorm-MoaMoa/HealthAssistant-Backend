package MoaMoa.example.HealthAssistant.aspect;

import MoaMoa.example.HealthAssistant.annotation.AdminAuditLog;
import MoaMoa.example.HealthAssistant.dto.admin.AuditLogCreateRequestDto;
import MoaMoa.example.HealthAssistant.service.admin.AuditLogService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;

@Aspect
@Component
@RequiredArgsConstructor
public class AdminAuditLogAspect {

    private final AuditLogService auditLogService;

    @AfterReturning(pointcut = "@annotation(MoaMoa.example.HealthAssistant.annotation.AdminAuditLog)", returning = "result")
    public void logAfterReturning(JoinPoint joinPoint, Object result) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        AdminAuditLog adminAuditLog = method.getAnnotation(AdminAuditLog.class);

        String operatorEmail = "시스템";
        try {
            Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            if (principal instanceof Jwt) {
                operatorEmail = ((Jwt) principal).getClaimAsString("email");
            } else if (principal instanceof String) {
                operatorEmail = (String) principal;
            }
        } catch (Exception e) {
            // 인증 정보 없음
        }

        String ipAddress = "127.0.0.1";
        String clientInfo = "Unknown";
        String requestMethod = "UNKNOWN";

        try {
            ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes != null) {
                HttpServletRequest request = attributes.getRequest();
                ipAddress = getClientIp(request);
                clientInfo = request.getHeader("User-Agent");
                if (clientInfo != null && clientInfo.length() > 255) {
                    clientInfo = clientInfo.substring(0, 250);
                }
                requestMethod = request.getMethod();
            }
        } catch (Exception e) {
            // request 정보 없음
        }

        AuditLogCreateRequestDto logDto = new AuditLogCreateRequestDto();
        logDto.setModuleCode(adminAuditLog.moduleCode());
        logDto.setModuleName(adminAuditLog.moduleName());
        logDto.setActionType(adminAuditLog.actionType());
        
        logDto.setTargetType("자동 수집됨");
        logDto.setTargetId("-");
        logDto.setTargetName("-");
        logDto.setBefore("-");
        logDto.setAfter("작업 완료");
        logDto.setSummary("관리자 행위 자동 로깅");
        
        logDto.setOperatorEmail(operatorEmail);
        logDto.setRequestMethod(requestMethod);

        try {
            auditLogService.recordLog(operatorEmail, logDto, ipAddress, clientInfo);
        } catch (Exception e) {
            System.err.println("Audit Log 자동 기록 중 오류: " + e.getMessage());
        }
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.split(",")[0].trim();
        }
        ip = request.getHeader("CloudFront-Viewer-Address");
        if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.split(":")[0].trim();
        }
        ip = request.getHeader("Proxy-Client-IP");
        if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
            return ip;
        }
        ip = request.getHeader("WL-Proxy-Client-IP");
        if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
            return ip;
        }
        ip = request.getHeader("HTTP_CLIENT_IP");
        if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
            return ip;
        }
        ip = request.getHeader("HTTP_X_FORWARDED_FOR");
        if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
