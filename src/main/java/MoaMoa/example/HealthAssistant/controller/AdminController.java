package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.admin.AdminStatisticsDto;
import MoaMoa.example.HealthAssistant.dto.admin.AdminUserDto;
import MoaMoa.example.HealthAssistant.dto.admin.CognitoMismatchReportDto;
import MoaMoa.example.HealthAssistant.service.UserAccountDeletionService;
import MoaMoa.example.HealthAssistant.service.admin.AdminService;
import MoaMoa.example.HealthAssistant.annotation.AdminAuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Tag(name = "Admin", description = "관리자 전용 API (JWT 토큰 필수)")
public class AdminController {

    private final AdminService adminService;
    private final UserRepository userRepository;

    @GetMapping("/me")
    @Operation(summary = "관리자 인증 확인", description = "JWT 토큰에서 로그인한 관리자의 역할 및 세부 메뉴 권한 정보를 반환합니다.")
    public ResponseEntity<ApiResponseDto<Map<String, Object>>> getAdminInfo(
            @AuthenticationPrincipal Jwt jwt) {

        String email = jwt.getClaimAsString("email");
        java.util.Set<String> roles = java.util.Collections.emptySet();
        java.util.Set<String> permissions = java.util.Collections.emptySet();

        if (email != null) {
            java.util.Optional<User> userOpt = userRepository.findByEmailIgnoreCase(email);
            if (userOpt.isPresent()) {
                User user = userOpt.get();
                if (user.getStatus() != null && !"ACTIVE".equalsIgnoreCase(user.getStatus())) {
                    throw new org.springframework.security.access.AccessDeniedException("비활성화된 관리자 계정입니다.");
                }
                roles = user.getRoles() != null && !user.getRoles().isEmpty() ? user.getRoles() : java.util.Collections.emptySet();
                permissions = user.getPermissions() != null ? user.getPermissions() : java.util.Collections.emptySet();
            }
        }

        permissions = MoaMoa.example.HealthAssistant.service.admin.AdminRolePermissions.resolvePermissions(roles, permissions);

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

    @GetMapping("/users")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN')")
    @Operation(summary = "전체 유저 목록 조회", description = "전체 사용자 목록을 페이징하여 조회합니다.")
    public ResponseEntity<ApiResponseDto<Page<AdminUserDto>>> getAllUsers(
            @AuthenticationPrincipal Jwt jwt,
            Pageable pageable) {
        
        Page<AdminUserDto> users = adminService.getAllUsers(pageable);
        return ResponseEntity.ok(ApiResponseDto.success("유저 목록 조회 성공", users));
    }

    @GetMapping("/users/cognito-mismatch")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "RDS↔Cognito 불일치 감사 리포트 조회", description = "[SUPER_ADMIN 전용] Cognito에 없거나 UUID sub가 불일치하는 RDS 계정 목록과 연관 레코드 수를 조회합니다.")
    public ResponseEntity<ApiResponseDto<CognitoMismatchReportDto>> getCognitoMismatchReport(
            @AuthenticationPrincipal Jwt jwt) {

        CognitoMismatchReportDto report = adminService.getCognitoMismatchReport();
        return ResponseEntity.ok(ApiResponseDto.success("RDS↔Cognito 계정 정합성 리포트 조회 성공", report));
    }

    @DeleteMapping("/users/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "RDS 계정 정리 삭제", description = "[SUPER_ADMIN 전용] 불일치/유령 계정을 RDS에서 영구 삭제합니다. 공지사항과 문의 답변은 활성 SUPER_ADMIN에게 이관됩니다.")
    @AdminAuditLog(moduleCode = "A-07", moduleName = "관리자 계정", actionType = "삭제")
    public ResponseEntity<ApiResponseDto<UserAccountDeletionService.DeletionResult>> deleteUser(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {

        String operatorSub = jwt != null ? jwt.getSubject() : null;
        String operatorEmail = jwt != null ? jwt.getClaimAsString("email") : null;
        UserAccountDeletionService.DeletionResult result = adminService.deleteUser(id, operatorSub, operatorEmail);
        return ResponseEntity.ok(ApiResponseDto.success("RDS 계정이 성공적으로 삭제되었습니다.", result));
    }

    @GetMapping("/users/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN')")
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
    @AdminAuditLog(moduleCode = "A-07", moduleName = "관리자 계정", actionType = "등록")
    public ResponseEntity<ApiResponseDto<AdminUserDto>> createAdminUser(
            @AuthenticationPrincipal Jwt jwt,
            @jakarta.validation.Valid @RequestBody MoaMoa.example.HealthAssistant.dto.admin.AdminCreateRequestDto dto) {
        
        AdminUserDto createdUser = adminService.createAdminUser(dto);
        return ResponseEntity.ok(ApiResponseDto.success("관리자 계정이 성공적으로 발급되었습니다.", createdUser));
    }

    @PutMapping("/users/{id}/status")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN')")
    @Operation(summary = "유저 상태 변경", description = "특정 사용자의 상태를 변경합니다. (예: ACTIVE, INACTIVE, BANNED)")
    public ResponseEntity<ApiResponseDto<Void>> updateUserStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestParam String status) {
        
        String operatorSub = jwt != null ? jwt.getSubject() : null;
        String operatorEmail = jwt != null ? jwt.getClaimAsString("email") : null;
        adminService.updateUserStatus(id, status, operatorSub, operatorEmail);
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

    @PutMapping("/users/{id}/permissions")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "유저 세부 권한 변경", description = "[SUPER_ADMIN 전용] 특정 사용자의 세부 메뉴 권한을 변경합니다.")
    public ResponseEntity<ApiResponseDto<Void>> updateUserPermissions(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody java.util.Set<String> permissions) {
        
        adminService.updateUserPermissions(id, permissions);
        return ResponseEntity.ok(ApiResponseDto.success("유저 세부 권한이 변경되었습니다.", null));
    }

    @GetMapping("/statistics")
    @Operation(summary = "시스템 통계 조회", description = "대시보드에 표시할 시스템 전체 통계를 조회합니다.")
    public ResponseEntity<ApiResponseDto<AdminStatisticsDto>> getStatistics(
            @AuthenticationPrincipal Jwt jwt) {
        
        AdminStatisticsDto stats = adminService.getStatistics();
        return ResponseEntity.ok(ApiResponseDto.success("시스템 통계 조회 성공", stats));
    }
}

