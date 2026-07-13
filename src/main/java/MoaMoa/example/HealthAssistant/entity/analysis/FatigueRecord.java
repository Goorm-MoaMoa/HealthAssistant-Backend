package MoaMoa.example.HealthAssistant.entity.analysis;

import MoaMoa.example.HealthAssistant.entity.common.BaseTimeEntity;
import MoaMoa.example.HealthAssistant.entity.user.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

@Entity
@Table(name = "fatigue_records")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FatigueRecord extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "fatigue_record_id")
    private Long fatigueRecordId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "analysis_result_id", nullable = false)
    private AnalysisResult analysisResult;

    @Column(name = "assessment_date")
    private LocalDate assessmentDate;

    @Column(name = "total_score")
    private Integer totalScore;

    @Column(name = "risk_grade", length = 20)
    private String riskGrade;

    @Column(name = "primary_factors", columnDefinition = "TEXT")
    private String primaryFactors;
}
