package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.admin.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query("SELECT a FROM AuditLog a WHERE " +
           "(:startDate IS NULL OR a.createdAt >= :startDate) AND " +
           "(:endDate IS NULL OR a.createdAt <= :endDate) AND " +
           "(:moduleCode IS NULL OR :moduleCode = '전체' OR a.moduleCode = :moduleCode) AND " +
           "(:actionType IS NULL OR :actionType = '전체' OR a.actionType LIKE %:actionType%) AND " +
           "(:result IS NULL OR :result = '전체' OR a.result = :result) AND " +
           "(:operatorEmail IS NULL OR :operatorEmail = '전체' OR a.operatorEmail LIKE %:operatorEmail% OR a.operatorName LIKE %:operatorEmail%) AND " +
           "(:keyword IS NULL OR :keyword = '' OR " +
           "LOWER(COALESCE(a.targetName, '')) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(COALESCE(a.summary, '')) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(COALESCE(a.moduleName, '')) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(COALESCE(a.ipAddress, '')) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(COALESCE(a.operatorEmail, '')) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))")
    Page<AuditLog> searchAuditLogs(
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("moduleCode") String moduleCode,
            @Param("actionType") String actionType,
            @Param("result") String result,
            @Param("operatorEmail") String operatorEmail,
            @Param("keyword") String keyword,
            Pageable pageable
    );
}
