package MoaMoa.example.HealthAssistant.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Map;

@Getter
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ErrorResponseDto {

    private int status;
    private String error;
    private String message;
    private LocalDateTime timestamp;
    private Map<String, String> fieldErrors; // 유효성 검증 실패 시 필드별 에러 메시지

    /**
     * 일반 에러 응답 생성
     */
    public static ErrorResponseDto of(int status, String error, String message) {
        return ErrorResponseDto.builder()
                .status(status)
                .error(error)
                .message(message)
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * 유효성 검증 실패 에러 응답 생성 (필드별 상세 에러 포함)
     */
    public static ErrorResponseDto ofValidation(int status, String message, Map<String, String> fieldErrors) {
        return ErrorResponseDto.builder()
                .status(status)
                .error("Validation Failed")
                .message(message)
                .timestamp(LocalDateTime.now())
                .fieldErrors(fieldErrors)
                .build();
    }
}
