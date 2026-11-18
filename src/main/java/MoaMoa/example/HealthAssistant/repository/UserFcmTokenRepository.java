package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.push.UserFcmToken;
import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserFcmTokenRepository extends JpaRepository<UserFcmToken, Long> {

    // 특정 유저의 활성 토큰 목록
    List<UserFcmToken> findByUserAndIsActiveTrue(User user);

    // 모든 활성 토큰 목록 (전체 발송용)
    List<UserFcmToken> findByIsActiveTrue();

    // FCM 토큰으로 기존 등록 여부 확인
    Optional<UserFcmToken> findByFcmToken(String fcmToken);

    // 특정 유저의 FCM 토큰 존재 여부
    boolean existsByUserAndFcmToken(User user, String fcmToken);

    @Modifying
    @Query("DELETE FROM UserFcmToken t WHERE t.user.userId = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
