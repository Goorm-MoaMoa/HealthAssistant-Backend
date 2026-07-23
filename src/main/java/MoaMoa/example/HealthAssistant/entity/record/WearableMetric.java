package MoaMoa.example.HealthAssistant.entity.record;

import MoaMoa.example.HealthAssistant.entity.user.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "wearable_metrics")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WearableMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "metric_id")
    private UUID metricId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "record_date", nullable = false)
    private LocalDate recordDate;

    @Column(name = "active_calories")
    private Integer activeCalories;

    @Column(name = "step_count")
    private Integer stepCount;

    @Column(name = "sleep_duration_minutes")
    private Integer sleepDurationMinutes;

    @Column(name = "avg_heart_rate")
    private Integer avgHeartRate;

    @Column(name = "synced_at")
    private LocalDateTime syncedAt;
}
