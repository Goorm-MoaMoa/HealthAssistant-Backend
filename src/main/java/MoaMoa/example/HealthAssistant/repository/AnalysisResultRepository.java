package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.analysis.AnalysisResult;
import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnalysisResultRepository extends JpaRepository<AnalysisResult, Long> {
    Optional<AnalysisResult> findByUserAndTargetDate(User user, LocalDate targetDate);

    /** 특정 유저의 분석 결과를 최신순으로 조회 */
    List<AnalysisResult> findByUserOrderByTargetDateDesc(User user);

    /** 특정 유저의 분석 결과를 날짜 범위로 조회 (최신순) */
    List<AnalysisResult> findByUserAndTargetDateBetweenOrderByTargetDateDesc(User user, LocalDate startDate, LocalDate endDate);

    /** 특정 날짜에 수행된 전체 분석 결과 개수 */
    long countByTargetDate(LocalDate targetDate);

    @Query("SELECT ar.user.userId, COUNT(ar) FROM AnalysisResult ar GROUP BY ar.user.userId")
    List<Object[]> countGroupedByUserId();

    @Modifying
    @Query("DELETE FROM AnalysisResult ar WHERE ar.user.userId = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
