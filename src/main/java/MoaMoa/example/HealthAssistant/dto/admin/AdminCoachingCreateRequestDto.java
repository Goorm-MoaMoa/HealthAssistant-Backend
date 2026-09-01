package MoaMoa.example.HealthAssistant.dto.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminCoachingCreateRequestDto {
    private String userEmail;
    private String category; // SLEEP, ACTIVITY, HEART_RATE, BODY, FATIGUE, GENERAL
    private String message;
}
