package MoaMoa.example.HealthAssistant.repository;

import MoaMoa.example.HealthAssistant.entity.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.email = :email")
    Optional<User> lockByEmail(@Param("email") String email);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> lockByEmailIgnoreCase(@Param("email") String email);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.userId = :id")
    Optional<User> lockById(@Param("id") UUID id);

    Optional<User> findByEmail(String email);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmail(String email);

    @Query("""
            SELECT DISTINCT u FROM User u
            JOIN u.roles r
            WHERE r IN ('SUPER_ADMIN', 'ROLE_SUPER_ADMIN')
              AND u.status = 'ACTIVE'
              AND u.userId <> :excludedUserId
            ORDER BY u.createdAt ASC, u.userId ASC
            """)
    List<User> findActiveSuperAdminsExcluding(@Param("excludedUserId") UUID excludedUserId);
    
    /** 특정 상태의 사용자 수 조회 (전체) */
    long countByStatus(String status);

    @Query("SELECT COUNT(DISTINCT u) FROM User u JOIN u.roles r WHERE r IN ('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN', 'MONITORING_ADMIN')")
    long countAdmins();

    @Query("SELECT COUNT(DISTINCT u) FROM User u JOIN u.roles r WHERE r IN ('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN', 'MONITORING_ADMIN') AND u.status = :status")
    long countAdminsByStatus(@Param("status") String status);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.status = :status WHERE LOWER(u.email) = LOWER(:email)")
    int updateStatusByEmail(@Param("email") String email, @Param("status") String status);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.status = :status WHERE u.userId = :userId")
    int updateStatusByUserId(@Param("userId") UUID userId, @Param("status") String status);
}