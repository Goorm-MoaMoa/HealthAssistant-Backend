package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.admin.ServiceSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ServiceSettingRepository extends JpaRepository<ServiceSetting, Long> {
    Optional<ServiceSetting> findTopByOrderBySettingIdDesc();
}
