package MoaMoa.example.HealthAssistant.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@AllArgsConstructor
@Builder
public class UserResponseDto {

    private UUID userId;
    private String email;
    private String nickname;
    private LocalDate birthDate;
    private Double height;
    private Double weight;
    private String healthGoal;
    // password는 의도적으로 제외 — Entity가 직접 노출되지 않도록 보호
}
