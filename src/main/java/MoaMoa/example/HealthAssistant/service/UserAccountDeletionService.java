package MoaMoa.example.HealthAssistant.service;

import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.exception.ConflictException;
import MoaMoa.example.HealthAssistant.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 사용자·관리자 계정 하드 삭제 및 비활성화 동기화를 담당하는 공용 트랜잭션 서비스.
 * 모든 FK 연관 테이블을 위상 정렬 순서대로 정리하며, 공지사항 및 문의 답변 작성자는 활성 SUPER_ADMIN으로 이관합니다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserAccountDeletionService {

    private final UserRepository userRepository;
    private final NoticeRepository noticeRepository;
    private final InquiryRepository inquiryRepository;
    private final InquiryCommentRepository inquiryCommentRepository;
    private final CoachingMessageRepository coachingMessageRepository;
    private final FatigueRecordRepository fatigueRecordRepository;
    private final AnalysisResultRepository analysisResultRepository;
    private final InbodyRecordRepository inbodyRecordRepository;
    private final WearableMetricRepository wearableMetricRepository;
    private final UserFcmTokenRepository userFcmTokenRepository;
    private final AnalysisOutboxRepository analysisOutboxRepository;
    private final AnalysisJobRepository analysisJobRepository;

    public record DeletionResult(
            UUID userId,
            String email,
            long reassignedNotices,
            long reassignedInquiryComments,
            UUID reassignedToUserId
    ) {}

    /**
     * userId로 계정을 영구 삭제합니다. 존재하지 않으면 IllegalArgumentException을 던집니다.
     */
    @Transactional
    public DeletionResult deleteByUserId(UUID userId) {
        User targetUser = userRepository.lockById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 유저를 찾을 수 없습니다. ID: " + userId));
        return deleteLockedUser(targetUser);
    }

    /**
     * 이메일(대소문자 무시) 또는 UUID 문자열로 계정을 찾아 영구 삭제합니다.
     * 이미 DB에 없으면 empty를 반환해 웹훅 재전송에 대해 멱등하게 동작합니다.
     */
    @Transactional
    public Optional<DeletionResult> deleteByIdentifierIfPresent(String identifier) {
        return findLockedUserByIdentifier(identifier).map(this::deleteLockedUser);
    }

    private static final Set<String> INACTIVE_STATUSES = Set.of("INACTIVE", "BANNED", "WITHDRAWN");

    /**
     * 이메일(대소문자 무시) 또는 UUID 문자열로 계정을 찾아 상태를 INACTIVE로 변경합니다.
     * 이미 비활성 계열(INACTIVE/BANNED/WITHDRAWN) 상태인 경우 기존 세부 상태를 덮어쓰지 않고 유지합니다.
     */
    @Transactional
    public boolean deactivateByIdentifierIfPresent(String identifier) {
        Optional<User> userOpt = findLockedUserByIdentifier(identifier);
        if (userOpt.isEmpty()) {
            return false;
        }
        User user = userOpt.get();
        String currentStatus = user.getStatus() != null
                ? user.getStatus().trim().toUpperCase(java.util.Locale.ROOT)
                : "";
        if (INACTIVE_STATUSES.contains(currentStatus)) {
            log.info(">>> User already in inactive state ({}); preserving status: userId={}, email={}",
                    currentStatus, user.getUserId(), user.getEmail());
            return true;
        }
        user.setStatus("INACTIVE");
        userRepository.flush();
        log.info(">>> User deactivated in RDS: userId={}, email={}", user.getUserId(), user.getEmail());
        return true;
    }

    /**
     * 이메일(대소문자 무시) 또는 UUID 문자열로 계정을 찾아 상태를 ACTIVE로 변경합니다.
     */
    @Transactional
    public boolean activateByIdentifierIfPresent(String identifier) {
        Optional<User> userOpt = findLockedUserByIdentifier(identifier);
        if (userOpt.isEmpty()) {
            return false;
        }
        User user = userOpt.get();
        user.setStatus("ACTIVE");
        userRepository.flush();
        log.info(">>> User activated in RDS: userId={}, email={}", user.getUserId(), user.getEmail());
        return true;
    }

    private Optional<User> findLockedUserByIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return Optional.empty();
        }
        String target = identifier.trim();
        Optional<User> byEmail = userRepository.lockByEmailIgnoreCase(target);
        if (byEmail.isPresent()) {
            return byEmail;
        }
        try {
            UUID uuid = UUID.fromString(target);
            return userRepository.lockById(uuid);
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }

    private DeletionResult deleteLockedUser(User targetUser) {
        UUID userId = targetUser.getUserId();
        String email = targetUser.getEmail();

        // 1. 삭제 대상 사용자가 작성한 고객문의에 달린 모든 댓글을 먼저 제거한 뒤, 보존할 작성물(공지/관리자 답변)을 확인
        inquiryCommentRepository.deleteByInquiryAuthorUserId(userId);

        long noticeCount = noticeRepository.countByAuthor_UserId(userId);
        long adminCommentCount = inquiryCommentRepository.countByAdmin_UserId(userId);
        long reassignedNotices = 0;
        long reassignedComments = 0;
        UUID successorId = null;

        if (noticeCount > 0 || adminCommentCount > 0) {
            List<User> activeSuperAdmins = userRepository.findActiveSuperAdminsExcluding(userId);
            if (activeSuperAdmins.isEmpty()) {
                throw new ConflictException(
                        "삭제 대상 계정이 작성한 공지사항(" + noticeCount + "건) 또는 문의 답변(" + adminCommentCount
                                + "건)을 승계할 활성 SUPER_ADMIN 계정이 없어 삭제할 수 없습니다.");
            }
            User successor = activeSuperAdmins.get(0);
            successorId = successor.getUserId();
            if (noticeCount > 0) {
                reassignedNotices = noticeRepository.reassignAuthor(userId, successor);
            }
            if (adminCommentCount > 0) {
                reassignedComments = inquiryCommentRepository.reassignAdmin(userId, successor);
            }
            log.info(">>> Reassigned authored records before user deletion: fromUserId={}, toSuperAdminId={}, notices={}, comments={}",
                    userId, successorId, reassignedNotices, reassignedComments);
        }

        // 2. 나머지 자식 엔티티들을 FK 의존성 역순(leaf -> parent)으로 삭제
        inquiryRepository.deleteByAuthorUserId(userId);
        coachingMessageRepository.deleteAllRelatedToUser(userId);
        fatigueRecordRepository.deleteAllRelatedToUser(userId);
        analysisResultRepository.deleteByUserId(userId);
        inbodyRecordRepository.deleteByUserId(userId);
        wearableMetricRepository.deleteByUserId(userId);
        userFcmTokenRepository.deleteByUserId(userId);

        analysisOutboxRepository.deleteByJob_UserId(userId);
        analysisOutboxRepository.flush();
        analysisJobRepository.deleteByUserId(userId);
        analysisJobRepository.flush();

        // 3. 컬렉션 테이블(user_roles, user_permissions) 정리 후 users 행 삭제
        targetUser.getRoles().clear();
        targetUser.getPermissions().clear();
        userRepository.flush();
        userRepository.delete(targetUser);
        userRepository.flush();

        log.info(">>> User hard-deleted from RDS: userId={}, email={}", userId, email);
        return new DeletionResult(userId, email, reassignedNotices, reassignedComments, successorId);
    }
}
