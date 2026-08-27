package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.record.WearableMetric;
import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WearableMetricRepository extends JpaRepository<WearableMetric, UUID> {
    Optional<WearableMetric> findByUserAndRecordDate(User user, LocalDate recordDate);
    List<WearableMetric> findAllByUserOrderByRecordDateDesc(User user);
    List<WearableMetric> findByRecordDate(LocalDate recordDate);
}
