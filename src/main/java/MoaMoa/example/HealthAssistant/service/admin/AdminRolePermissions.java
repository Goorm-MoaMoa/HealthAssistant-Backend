package MoaMoa.example.HealthAssistant.service.admin;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 관리자 역할(Role)별 기본 메뉴 접근 권한(Permission) 단일 정의.
 */
public final class AdminRolePermissions {

    public static final Set<String> SUPER_ADMIN_PERMISSIONS = Set.of(
            "DASHBOARD_READ", "INQUIRY_MANAGE", "ERROR_LOG_MANAGE",
            "NOTICE_MANAGE", "USER_MANAGE", "ADMIN_ACCOUNT_MANAGE",
            "COACHING_MANAGE", "PUSH_MANAGE", "SERVICE_SETTING", "AUDIT_LOG_READ"
    );

    public static final Set<String> ADMIN_PERMISSIONS = Set.of(
            "DASHBOARD_READ", "INQUIRY_MANAGE", "NOTICE_MANAGE",
            "USER_MANAGE", "COACHING_MANAGE", "PUSH_MANAGE",
            "SERVICE_SETTING", "AUDIT_LOG_READ"
    );

    public static final Set<String> CS_ADMIN_PERMISSIONS = Set.of(
            "DASHBOARD_READ", "INQUIRY_MANAGE", "NOTICE_MANAGE",
            "USER_MANAGE", "AUDIT_LOG_READ"
    );

    public static final Set<String> MONITORING_ADMIN_PERMISSIONS = Set.of(
            "DASHBOARD_READ", "ERROR_LOG_MANAGE", "SERVICE_SETTING", "AUDIT_LOG_READ"
    );

    private AdminRolePermissions() {
    }

    /**
     * SUPER_ADMIN은 항상 전체 권한을 보장하며, 그 외 역할은 저장된 세부 권한이 비어 있을 때만 역할별 기본 권한을 부여합니다.
     */
    public static Set<String> resolvePermissions(Set<String> roles, Set<String> storedPermissions) {
        if (roles == null || roles.isEmpty()) {
            return Collections.emptySet();
        }
        if (hasRole(roles, "SUPER_ADMIN")) {
            return SUPER_ADMIN_PERMISSIONS;
        }
        if (storedPermissions != null && !storedPermissions.isEmpty()) {
            return Collections.unmodifiableSet(new LinkedHashSet<>(storedPermissions));
        }
        if (hasRole(roles, "CS_ADMIN")) {
            return CS_ADMIN_PERMISSIONS;
        }
        if (hasRole(roles, "MONITORING_ADMIN")) {
            return MONITORING_ADMIN_PERMISSIONS;
        }
        return ADMIN_PERMISSIONS;
    }

    private static boolean hasRole(Set<String> roles, String targetRole) {
        return roles.contains(targetRole) || roles.contains("ROLE_" + targetRole);
    }
}
