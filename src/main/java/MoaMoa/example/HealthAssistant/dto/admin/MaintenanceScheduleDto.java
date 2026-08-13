package MoaMoa.example.HealthAssistant.dto.admin;

import MoaMoa.example.HealthAssistant.entity.admin.MaintenanceSchedule;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaintenanceScheduleDto {
    private Long id;
    private LocalDate date;
    private String startTime;
    private String endTime;
    private String memo;
    private String status;
    private String createdBy;
    private LocalDateTime createdAt;

    public static MaintenanceScheduleDto fromEntity(MaintenanceSchedule entity) {
        return MaintenanceScheduleDto.builder()
                .id(entity.getId())
                .date(entity.getDate())
                .startTime(entity.getStartTime())
                .endTime(entity.getEndTime())
                .memo(entity.getMemo())
                .status(entity.getStatus())
                .createdBy(entity.getCreatedBy())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
