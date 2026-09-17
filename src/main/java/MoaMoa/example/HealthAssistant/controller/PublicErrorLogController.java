package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.service.admin.ErrorLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/public/errors")
@RequiredArgsConstructor
@Tag(name = "PublicErrorLog", description = "클라이언트(로그인 실패 등) 에러 로깅 수신 전용 공개 API")
public class PublicErrorLogController {

    private final ErrorLogService errorLogService;

    @Data
    public static class ClientErrorRequest {
        private String errorCode;
        private String message;
        private String userEmail;
        private String requestPath;
    }

    @PostMapping
    @Operation(summary = "클라이언트 에러/로그인 실패 기록", description = "로그인 전 프론트엔드에서 발생한 인증 실패 및 클라이언트 에러를 백엔드 에러 로그로 기록합니다.")
    public ResponseEntity<ApiResponseDto<Void>> reportClientError(
            @RequestBody ClientErrorRequest req,
            HttpServletRequest request) {

        errorLogService.saveClientErrorLog(
                req.getErrorCode(),
                req.getMessage(),
                req.getUserEmail(),
                req.getRequestPath(),
                request
        );

        return ResponseEntity.ok(ApiResponseDto.success("에러 로그가 기록되었습니다.", null));
    }
}
