package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/admin")
@Tag(name = "Admin", description = "관리자 전용 API (JWT 토큰 필수)")
public class AdminController {

    @GetMapping("/me")
    @Operation(summary = "관리자 인증 확인", description = "JWT 토큰에서 로그인한 관리자 정보를 반환합니다.")
    public ResponseEntity<ApiResponseDto<Map<String, Object>>> getAdminInfo(
            @AuthenticationPrincipal Jwt jwt) {

        Map<String, Object> adminInfo = Map.of(
                "sub", jwt.getSubject(),
                "email", jwt.getClaimAsString("email") != null ? jwt.getClaimAsString("email") : "N/A",
                "tokenIssuer", jwt.getIssuer().toString(),
                "issuedAt", jwt.getIssuedAt().toString(),
                "expiresAt", jwt.getExpiresAt().toString()
        );

        return ResponseEntity.ok(ApiResponseDto.success(adminInfo));
    }
}
