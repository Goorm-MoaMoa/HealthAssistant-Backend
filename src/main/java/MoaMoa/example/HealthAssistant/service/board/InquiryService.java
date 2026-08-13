package MoaMoa.example.HealthAssistant.service.board;

import MoaMoa.example.HealthAssistant.dto.board.InquiryCommentRequestDto;
import MoaMoa.example.HealthAssistant.dto.board.InquiryCommentResponseDto;
import MoaMoa.example.HealthAssistant.dto.board.InquiryRequestDto;
import MoaMoa.example.HealthAssistant.dto.board.InquiryResponseDto;
import MoaMoa.example.HealthAssistant.entity.board.Inquiry;
import MoaMoa.example.HealthAssistant.entity.board.InquiryComment;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.InquiryCommentRepository;
import MoaMoa.example.HealthAssistant.repository.InquiryRepository;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InquiryService {

    private final InquiryRepository inquiryRepository;
    private final InquiryCommentRepository inquiryCommentRepository;
    private final UserRepository userRepository;

    // ==========================================
    // 이용자 기능
    // ==========================================

    @Transactional
    public InquiryResponseDto createInquiry(String email, InquiryRequestDto dto) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        Inquiry inquiry = Inquiry.builder()
                .title(dto.getTitle())
                .content(dto.getContent())
                .author(user)
                .build();

        inquiryRepository.save(inquiry);
        return InquiryResponseDto.fromEntity(inquiry);
    }

    public Page<InquiryResponseDto> getMyInquiries(String email, Pageable pageable) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        return inquiryRepository.findAllByAuthor(user, pageable)
                .map(InquiryResponseDto::fromEntity);
    }

    @Transactional
    public void deleteMyInquiry(String email, Long inquiryId) {
        Inquiry inquiry = inquiryRepository.findById(inquiryId)
                .orElseThrow(() -> new IllegalArgumentException("해당 문의를 찾을 수 없습니다."));

        if (!inquiry.getAuthor().getEmail().equals(email)) {
            throw new AccessDeniedException("본인의 문의글만 삭제할 수 있습니다.");
        }

        inquiryRepository.delete(inquiry);
    }

    // ==========================================
    // 관리자 전용 기능
    // ==========================================

    public Page<InquiryResponseDto> getAllInquiries(Pageable pageable) {
        return inquiryRepository.findAll(pageable)
                .map(InquiryResponseDto::fromEntity);
    }

    @Transactional
    public void deleteInquiryAsAdmin(Long inquiryId) {
        Inquiry inquiry = inquiryRepository.findById(inquiryId)
                .orElseThrow(() -> new IllegalArgumentException("해당 문의를 찾을 수 없습니다."));
        inquiryRepository.delete(inquiry);
    }

    @Transactional
    public InquiryCommentResponseDto addComment(String adminEmail, Long inquiryId, InquiryCommentRequestDto dto) {
        User admin = userRepository.findByEmail(adminEmail)
                .orElseThrow(() -> new IllegalArgumentException("관리자를 찾을 수 없습니다."));

        Inquiry inquiry = inquiryRepository.findById(inquiryId)
                .orElseThrow(() -> new IllegalArgumentException("해당 문의를 찾을 수 없습니다."));

        InquiryComment comment = InquiryComment.builder()
                .content(dto.getContent())
                .inquiry(inquiry)
                .admin(admin)
                .build();

        inquiryCommentRepository.save(comment);

        // 문의 상태 업데이트 (답변 완료)
        inquiry.setStatus("ANSWERED");

        return InquiryCommentResponseDto.fromEntity(comment);
    }

    @Transactional
    public void updateInquiryMemo(Long inquiryId, String memo) {
        Inquiry inquiry = inquiryRepository.findById(inquiryId)
                .orElseThrow(() -> new IllegalArgumentException("해당 문의를 찾을 수 없습니다."));

        inquiry.setMemo(memo);
    }
}
