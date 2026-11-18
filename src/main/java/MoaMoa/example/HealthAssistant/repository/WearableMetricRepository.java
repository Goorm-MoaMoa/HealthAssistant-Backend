package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.record.WearableMetric;
import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WearableMetricRepository extends JpaRepository<WearableMetric, UUID> {
    Optional<WearableMetric> findByUserAndRecordDate(User user, LocalDate recordDate);
    List<WearableMetric> findAllByUserOrderByRecordDateDesc(User user);
    List<WearableMetric> findByRecordDate(LocalDate recordDate);

    @Query("SELECT wm.user.userId, COUNT(wm) FROM WearableMetric wm GROUP BY wm.user.userId")
    List<Object[]> countGroupedByUserId();

    @Modifying
    @Query("DELETE FROM WearableMetric wm WHERE wm.user.userId = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
