package MoaMoa.example.HealthAssistant.exception;

/**
 * 비즈니스 상태 충돌로 요청을 수행할 수 없을 때 사용하는 예외 (HTTP 409 Conflict).
 */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
