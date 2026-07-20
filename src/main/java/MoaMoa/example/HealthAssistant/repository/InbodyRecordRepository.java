package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.record.InbodyRecord;
import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface InbodyRecordRepository extends JpaRepository<InbodyRecord, Long> {
    Optional<InbodyRecord> findByUserAndMeasuredDate(User user, LocalDate measuredDate);
    List<InbodyRecord> findAllByUserOrderByMeasuredDateDesc(User user);
    Optional<InbodyRecord> findTopByUserOrderByMeasuredDateDesc(User user);
}
