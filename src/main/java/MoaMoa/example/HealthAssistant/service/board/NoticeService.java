package MoaMoa.example.HealthAssistant.service.board;

import MoaMoa.example.HealthAssistant.dto.board.NoticeRequestDto;
import MoaMoa.example.HealthAssistant.dto.board.NoticeResponseDto;
import MoaMoa.example.HealthAssistant.entity.board.Notice;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.NoticeRepository;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NoticeService {

    private final NoticeRepository noticeRepository;
    private final UserRepository userRepository;

    public Page<NoticeResponseDto> getAllNotices(Pageable pageable) {
        return noticeRepository.findAll(pageable)
                .map(NoticeResponseDto::fromEntity);
    }

    public NoticeResponseDto getNoticeDetail(Long noticeId) {
        Notice notice = noticeRepository.findById(noticeId)
                .orElseThrow(() -> new IllegalArgumentException("해당 공지사항을 찾을 수 없습니다."));
        return NoticeResponseDto.fromEntity(notice);
    }

    @Transactional
    public NoticeResponseDto createNotice(String adminEmail, NoticeRequestDto dto) {
        User admin = userRepository.findByEmail(adminEmail)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        Notice notice = Notice.builder()
                .title(dto.getTitle())
                .content(dto.getContent())
                .author(admin)
                .build();

        noticeRepository.save(notice);
        return NoticeResponseDto.fromEntity(notice);
    }

    @Transactional
    public NoticeResponseDto updateNotice(Long noticeId, NoticeRequestDto dto) {
        Notice notice = noticeRepository.findById(noticeId)
                .orElseThrow(() -> new IllegalArgumentException("해당 공지사항을 찾을 수 없습니다."));

        notice.setTitle(dto.getTitle());
        notice.setContent(dto.getContent());

        return NoticeResponseDto.fromEntity(notice);
    }

    @Transactional
    public void deleteNotice(Long noticeId) {
        if (!noticeRepository.existsById(noticeId)) {
            throw new IllegalArgumentException("해당 공지사항을 찾을 수 없습니다.");
        }
        noticeRepository.deleteById(noticeId);
    }
}
