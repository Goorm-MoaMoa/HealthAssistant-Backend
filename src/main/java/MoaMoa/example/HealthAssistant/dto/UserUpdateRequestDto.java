package MoaMoa.example.HealthAssistant.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class UserUpdateRequestDto {

    private String nickname;
    private LocalDate birthDate;
    private Double height;
    private Double weight;
    private String healthGoal;
}
