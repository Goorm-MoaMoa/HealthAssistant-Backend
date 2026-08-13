package MoaMoa.example.HealthAssistant.dto.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.Set;

@Getter @Setter
@NoArgsConstructor
@Schema(description = "관리자 계정 강제 발급 요청 DTO")
public class AdminCreateRequestDto {

    @NotBlank(message = "이메일은 필수입니다.")
    @Email(message = "올바른 이메일 형식이 아닙니다.")
    @Schema(description = "관리자 이메일")
    private String email;

    @NotBlank(message = "초기 비밀번호는 필수입니다.")
    @Schema(description = "초기 영구 비밀번호")
    private String password;

    @NotBlank(message = "이름(닉네임)은 필수입니다.")
    @Schema(description = "관리자 이름")
    private String name;

    @Schema(description = "초기 부여 권한 목록 (예: CS_ADMIN, STATS_ADMIN 등)")
    private Set<String> roles;

    @Schema(description = "세부 메뉴 접근 권한 목록 (예: DASHBOARD_READ, NOTICE_MANAGE 등)")
    private Set<String> permissions;
}
