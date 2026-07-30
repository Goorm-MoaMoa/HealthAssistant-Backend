package MoaMoa.example.HealthAssistant.entity.admin;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaintenanceSchedule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDate date;
    private String startTime;
    private String endTime;

    @Column(columnDefinition = "TEXT")
    private String memo;

    private String status;
    private String createdBy;
    private LocalDateTime createdAt;
}
