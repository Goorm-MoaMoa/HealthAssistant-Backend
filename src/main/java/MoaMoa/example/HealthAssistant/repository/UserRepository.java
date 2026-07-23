package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
    
    /** 특정 상태의 사용자 수 조회 */
    long countByStatus(String status);
}