package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.analysis.FatigueRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface FatigueRecordRepository extends JpaRepository<FatigueRecord, Long> {

    @Query("SELECT fr.user.userId, COUNT(fr) FROM FatigueRecord fr GROUP BY fr.user.userId")
    List<Object[]> countGroupedByUserId();

    @Modifying
    @Query("""
            DELETE FROM FatigueRecord fr
            WHERE fr.user.userId = :userId
               OR fr.analysisResult IN (SELECT ar FROM AnalysisResult ar WHERE ar.user.userId = :userId)
            """)
    void deleteAllRelatedToUser(@Param("userId") UUID userId);
}
