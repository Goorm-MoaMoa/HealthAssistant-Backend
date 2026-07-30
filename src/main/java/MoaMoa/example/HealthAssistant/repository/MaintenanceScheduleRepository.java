package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.admin.MaintenanceSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MaintenanceScheduleRepository extends JpaRepository<MaintenanceSchedule, Long> {
    List<MaintenanceSchedule> findAllByOrderByCreatedAtDesc();
}
