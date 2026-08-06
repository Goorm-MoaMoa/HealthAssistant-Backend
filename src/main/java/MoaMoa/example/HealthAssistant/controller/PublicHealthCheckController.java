package MoaMoa.example.HealthAssistant.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * ALB(Application Load Balancer) 및 외부 인프라 전용 공개 헬스체크 컨트롤러
 * 개인정보나 시스템 구조 노출 없이 단순 200 OK 상태만 응답합니다.
 */
@RestController
public class PublicHealthCheckController {

    @GetMapping("/api/health-check")
    public ResponseEntity<Map<String, String>> healthCheck() {
        return ResponseEntity.ok(Map.of("status", "UP"));
    }
}
