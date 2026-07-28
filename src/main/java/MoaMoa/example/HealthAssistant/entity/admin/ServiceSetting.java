package MoaMoa.example.HealthAssistant.entity.admin;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "service_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ServiceSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "setting_id")
    private Long settingId;

    @Column(name = "maintenance_enabled", nullable = false)
    private Boolean maintenanceEnabled;

    @Column(name = "maintenance_date", length = 20)
    private String maintenanceDate;

    @Column(name = "start_time", length = 10)
    private String startTime;

    @Column(name = "end_time", length = 10)
    private String endTime;

    @Column(name = "timezone", length = 50)
    private String timezone;

    @Column(name = "reason", length = 300)
    private String reason;

    @Column(name = "access_mode", length = 50)
    private String accessMode;

    @Column(name = "restricted_feature", length = 100)
    private String restrictedFeature;

    @Column(name = "notice_title", length = 100)
    private String noticeTitle;

    @Column(name = "notice_message", length = 1000)
    private String noticeMessage;

    @Column(name = "recovery_message", length = 500)
    private String recoveryMessage;

    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = LocalDateTime.now();
        if (this.maintenanceEnabled == null) {
            this.maintenanceEnabled = false;
        }
    }
}
