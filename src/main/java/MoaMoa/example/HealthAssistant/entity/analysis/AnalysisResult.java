package MoaMoa.example.HealthAssistant.entity.analysis;

import MoaMoa.example.HealthAssistant.entity.common.BaseTimeEntity;
import MoaMoa.example.HealthAssistant.entity.record.InbodyRecord;
import MoaMoa.example.HealthAssistant.entity.record.WearableMetric;
import MoaMoa.example.HealthAssistant.entity.user.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

@Entity
@Table(name = "analysis_results")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnalysisResult extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "analysis_result_id")
    private Long analysisResultId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inbody_record_id")
    private InbodyRecord inbodyRecord;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "metric_id")
    private WearableMetric wearableMetric;

    @Column(name = "analysis_date")
    private LocalDate analysisDate;

    @Column(name = "target_date")
    private LocalDate targetDate;

    @Column(name = "sleep_status", length = 20)
    private String sleepStatus;

    @Column(name = "activity_status", length = 20)
    private String activityStatus;

    @Column(name = "heart_rate_status", length = 20)
    private String heartRateStatus;

    @Column(name = "body_status", length = 20)
    private String bodyStatus;

    @Column(name = "fatigue_score")
    private Integer fatigueScore;

    @Column(name = "fatigue_level", length = 20)
    private String fatigueLevel;

    @Column(name = "main_factors", columnDefinition = "TEXT")
    private String mainFactors;

    @Column(name = "analysis_summary", columnDefinition = "TEXT")
    private String analysisSummary;

    @Column(name = "recommendation_summary", columnDefinition = "TEXT")
    private String recommendationSummary;
}
