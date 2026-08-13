package MoaMoa.example.HealthAssistant.dto.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Schema(description = "서비스 설정 변경 요청 DTO")
public class ServiceSettingUpdateRequestDto {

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
}
