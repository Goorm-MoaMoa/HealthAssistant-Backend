package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.admin.ServiceSettingDto;
import MoaMoa.example.HealthAssistant.dto.admin.ServiceSettingUpdateRequestDto;
import MoaMoa.example.HealthAssistant.service.admin.ServiceSettingService;
import MoaMoa.example.HealthAssistant.annotation.AdminAuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/service-settings")
@RequiredArgsConstructor
@Tag(name = "Service Settings", description = "시스템 및 점검 모드 서비스 설정 API")
public class ServiceSettingController {

    private final ServiceSettingService serviceSettingService;

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'MONITORING_ADMIN')")
    @Operation(summary = "서비스 설정 조회", description = "현재 운영 상태 및 점검 모드 설정을 조회합니다.")
    public ResponseEntity<ApiResponseDto<ServiceSettingDto>> getSetting() {
        ServiceSettingDto setting = serviceSettingService.getSetting();
        return ResponseEntity.ok(ApiResponseDto.success("서비스 설정 조회 성공", setting));
    }

    @PutMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "서비스 설정 변경", description = "[SUPER_ADMIN 전용] 서비스 운영 설정 및 유지보수 모드를 변경합니다.")
    @AdminAuditLog(moduleCode = "A-10", moduleName = "서비스 설정", actionType = "설정 변경")
    public ResponseEntity<ApiResponseDto<ServiceSettingDto>> updateSetting(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody ServiceSettingUpdateRequestDto dto) {

        String adminEmail = jwt != null ? jwt.getClaimAsString("email") : "admin@system.com";
        ServiceSettingDto updated = serviceSettingService.updateSetting(adminEmail, dto);
        return ResponseEntity.ok(ApiResponseDto.success("서비스 설정이 변경되었습니다.", updated));
    }
}
