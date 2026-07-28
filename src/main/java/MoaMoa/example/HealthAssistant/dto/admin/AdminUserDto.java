package MoaMoa.example.HealthAssistant.dto.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "관리자용 사용자 목록/상세 응답 DTO")
public class AdminUserDto {
    private UUID userId;
    private String email;
    private String nickname;
    private String gender;
    private Double height;
    private Double weight;
    private String healthGoal;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime lastLoginAt;
    private java.util.Set<String> roles;
    private java.util.Set<String> permissions;
}
