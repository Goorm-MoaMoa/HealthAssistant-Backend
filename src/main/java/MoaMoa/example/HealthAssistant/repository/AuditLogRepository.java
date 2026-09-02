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
           "a.createdAt BETWEEN :startDate AND :endDate AND " +
           "(:moduleCode = '' OR :moduleCode = '전체' OR a.moduleCode = :moduleCode) AND " +
           "(:actionType = '' OR :actionType = '전체' OR a.actionType LIKE %:actionType%) AND " +
           "(:result = '' OR :result = '전체' OR a.result = :result) AND " +
           "(:operatorEmail = '' OR :operatorEmail = '전체' OR a.operatorEmail LIKE %:operatorEmail% OR a.operatorName LIKE %:operatorEmail%) AND " +
           "(:keyword = '' OR " +
           "LOWER(COALESCE(a.targetName, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(COALESCE(a.summary, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(COALESCE(a.moduleName, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(COALESCE(a.ipAddress, '')) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(COALESCE(a.operatorEmail, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))")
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