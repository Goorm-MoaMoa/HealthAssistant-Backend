package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.record.InbodyRecord;
import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InbodyRecordRepository extends JpaRepository<InbodyRecord, Long> {
    Optional<InbodyRecord> findByUserAndMeasuredDate(User user, LocalDate measuredDate);
    List<InbodyRecord> findAllByUserOrderByMeasuredDateDesc(User user);
    Optional<InbodyRecord> findTopByUserOrderByMeasuredDateDesc(User user);

    @Query("SELECT ir.user.userId, COUNT(ir) FROM InbodyRecord ir GROUP BY ir.user.userId")
    List<Object[]> countGroupedByUserId();

    @Modifying
    @Query("DELETE FROM InbodyRecord ir WHERE ir.user.userId = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
