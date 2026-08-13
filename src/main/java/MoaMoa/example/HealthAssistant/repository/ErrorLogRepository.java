package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.admin.ErrorLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface ErrorLogRepository extends JpaRepository<ErrorLog, Long> {

    // 심각도별 조회 (페이징)
    Page<ErrorLog> findBySeverityOrderByCreatedAtDesc(String severity, Pageable pageable);

    // 상태별 조회 (페이징)
    Page<ErrorLog> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);

    // 심각도 + 상태 복합 조건
    Page<ErrorLog> findBySeverityAndStatusOrderByCreatedAtDesc(String severity, String status, Pageable pageable);

    // 전체 최신순 조회 (페이징)
    Page<ErrorLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    // 기간별 에러 건수 통계
    @Query("SELECT e.severity, COUNT(e) FROM ErrorLog e " +
            "WHERE e.createdAt >= :startDate " +
            "GROUP BY e.severity ORDER BY COUNT(e) DESC")
    List<Object[]> countBySeveritySince(@Param("startDate") LocalDateTime startDate);

    // 에러 코드별 통계
    @Query("SELECT e.errorCode, COUNT(e) FROM ErrorLog e " +
            "WHERE e.createdAt >= :startDate " +
            "GROUP BY e.errorCode ORDER BY COUNT(e) DESC")
    List<Object[]> countByErrorCodeSince(@Param("startDate") LocalDateTime startDate);

    // 미해결 에러 건수
    long countByStatusNot(String status);
}
