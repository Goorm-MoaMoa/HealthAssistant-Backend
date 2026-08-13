package MoaMoa.example.HealthAssistant.dto.admin;

import MoaMoa.example.HealthAssistant.entity.admin.ServiceSetting;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
@Schema(description = "서비스 설정 응답 DTO")
public class ServiceSettingDto {

    private Long settingId;
    private Boolean maintenanceEnabled;
    private String maintenanceDate;
    private String startTime;
    private String endTime;
    private String timezone;
    private String reason;
    private String accessMode;
    private String restrictedFeature;
    private String noticeTitle;
    private String noticeMessage;
    private String recoveryMessage;
    private String updatedBy;
    private LocalDateTime updatedAt;

    public static ServiceSettingDto fromEntity(ServiceSetting entity) {
        return ServiceSettingDto.builder()
                .settingId(entity.getSettingId())
                .maintenanceEnabled(entity.getMaintenanceEnabled())
                .maintenanceDate(entity.getMaintenanceDate())
                .startTime(entity.getStartTime())
                .endTime(entity.getEndTime())
                .timezone(entity.getTimezone())
                .reason(entity.getReason())
                .accessMode(entity.getAccessMode())
                .restrictedFeature(entity.getRestrictedFeature())
                .noticeTitle(entity.getNoticeTitle())
                .noticeMessage(entity.getNoticeMessage())
                .recoveryMessage(entity.getRecoveryMessage())
                .updatedBy(entity.getUpdatedBy())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
