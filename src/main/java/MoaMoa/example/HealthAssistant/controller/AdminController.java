package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.admin.AdminStatisticsDto;
import MoaMoa.example.HealthAssistant.dto.admin.AdminUserDto;
import MoaMoa.example.HealthAssistant.service.admin.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Tag(name = "Admin", description = "관리자 전용 API (JWT 토큰 필수)")
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/me")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('SUPER_ADMIN', 'CS_ADMIN')")
    @Operation(summary = "관리자 인증 확인", description = "JWT 토큰에서 로그인한 관리자의 역할 및 세부 메뉴 권한 정보를 반환합니다.")
    public ResponseEntity<ApiResponseDto<Map<String, Object>>> getAdminInfo(
            @AuthenticationPrincipal Jwt jwt) {

        String email = jwt.getClaimAsString("email");
        java.util.Set<String> roles = java.util.Collections.emptySet();
        java.util.Set<String> permissions = java.util.Collections.emptySet();

        if (email != null) {
            try {
                AdminUserDto detail = adminService.getAllUsers(Pageable.unpaged())
                        .stream().filter(u -> email.equalsIgnoreCase(u.getEmail()))
                        .findFirst().orElse(null);
                if (detail != null) {
                    roles = detail.getRoles() != null ? detail.getRoles() : java.util.Collections.emptySet();
                    permissions = detail.getPermissions() != null ? detail.getPermissions() : java.util.Collections.emptySet();
                }
            } catch (Exception ignored) {}
        }

        Map<String, Object> adminInfo = Map.of(
                "sub", jwt.getSubject(),
                "email", email != null ? email : "N/A",
                "roles", roles,
                "permissions", permissions,
                "tokenIssuer", jwt.getIssuer().toString(),
                "issuedAt", jwt.getIssuedAt().toString(),
                "expiresAt", jwt.getExpiresAt().toString()
        );

        return ResponseEntity.ok(ApiResponseDto.success("관리자 정보 및 권한 조회 완료", adminInfo));
    }

    @PutMapping("/users/{id}/permissions")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "관리자 세부 메뉴 권한 수정", description = "[SUPER_ADMIN 전용] 특정 관리자의 세부 메뉴 권한(permissions)을 변경합니다.")
    public ResponseEntity<ApiResponseDto<Void>> updateUserPermissions(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody java.util.Set<String> permissions) {

        adminService.updateUserPermissions(id, permissions);
        return ResponseEntity.ok(ApiResponseDto.success("관리자 세부 메뉴 권한 변경 성공", null));
    }

    @GetMapping("/users")
    @Operation(summary = "전체 유저 목록 조회", description = "전체 사용자 목록을 페이징하여 조회합니다.")
    public ResponseEntity<ApiResponseDto<Page<AdminUserDto>>> getAllUsers(
            @AuthenticationPrincipal Jwt jwt,
            Pageable pageable) {
        
        Page<AdminUserDto> users = adminService.getAllUsers(pageable);
        return ResponseEntity.ok(ApiResponseDto.success("유저 목록 조회 성공", users));
    }

    @GetMapping("/users/{id}")
    @Operation(summary = "특정 유저 상세 조회", description = "특정 사용자의 상세 정보를 조회합니다.")
    public ResponseEntity<ApiResponseDto<AdminUserDto>> getUserDetail(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        
        AdminUserDto user = adminService.getUserDetail(id);
        return ResponseEntity.ok(ApiResponseDto.success("유저 상세 조회 성공", user));
    }

    @PostMapping("/users")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "관리자 계정 발급 (초대)", description = "[SUPER_ADMIN 전용] 새로운 관리자 계정을 직접 발급합니다.")
    public ResponseEntity<ApiResponseDto<AdminUserDto>> createAdminUser(
            @AuthenticationPrincipal Jwt jwt,
            @jakarta.validation.Valid @RequestBody MoaMoa.example.HealthAssistant.dto.admin.AdminCreateRequestDto dto) {
        
        AdminUserDto createdUser = adminService.createAdminUser(dto);
        return ResponseEntity.ok(ApiResponseDto.success("관리자 계정이 성공적으로 발급되었습니다.", createdUser));
    }

    @PutMapping("/users/{id}/status")
    @Operation(summary = "유저 상태 변경", description = "특정 사용자의 상태를 변경합니다. (예: ACTIVE, INACTIVE, BANNED)")
    public ResponseEntity<ApiResponseDto<Void>> updateUserStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestParam String status) {
        
        adminService.updateUserStatus(id, status);
        return ResponseEntity.ok(ApiResponseDto.success("유저 상태가 변경되었습니다.", null));
    }

    @PutMapping("/users/{id}/roles")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "유저 권한 변경", description = "[SUPER_ADMIN 전용] 특정 사용자의 권한을 변경합니다.")
    public ResponseEntity<ApiResponseDto<Void>> updateUserRoles(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody java.util.Set<String> roles) {
        
        adminService.updateUserRoles(id, roles);
        return ResponseEntity.ok(ApiResponseDto.success("유저 권한이 변경되었습니다.", null));
    }

    @GetMapping("/statistics")
    @Operation(summary = "시스템 통계 조회", description = "대시보드에 표시할 시스템 전체 통계를 조회합니다.")
    public ResponseEntity<ApiResponseDto<AdminStatisticsDto>> getStatistics(
            @AuthenticationPrincipal Jwt jwt) {
        
        AdminStatisticsDto stats = adminService.getStatistics();
        return ResponseEntity.ok(ApiResponseDto.success("시스템 통계 조회 성공", stats));
    }
}

