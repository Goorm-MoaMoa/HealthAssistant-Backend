package MoaMoa.example.HealthAssistant.entity.record;

import MoaMoa.example.HealthAssistant.entity.common.BaseTimeEntity;
import MoaMoa.example.HealthAssistant.entity.user.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

@Entity
@Table(name = "inbody_records", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"user_id", "measured_date"})
})
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InbodyRecord extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "inbody_record_id")
    private Long inbodyRecordId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "measured_date", nullable = false)
    private LocalDate measuredDate;

    @Column(nullable = false)
    private Double weight;

    @Column(name = "skeletal_muscle_mass", nullable = false)
    private Double skeletalMuscleMass;

    @Column(name = "body_fat_percentage", nullable = false)
    private Double bodyFatPercentage;

    @Column(name = "basal_metabolic_rate")
    private Integer basalMetabolicRate;

    @Column
    private Double bmi;

    @Column(columnDefinition = "TEXT")
    private String memo;
}
