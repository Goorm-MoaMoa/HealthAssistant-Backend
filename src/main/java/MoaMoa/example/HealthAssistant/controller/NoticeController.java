package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.board.NoticeRequestDto;
import MoaMoa.example.HealthAssistant.dto.board.NoticeResponseDto;
import MoaMoa.example.HealthAssistant.service.board.NoticeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notices")
@RequiredArgsConstructor
@Tag(name = "Notice", description = "공지사항 API")
public class NoticeController {

    private final NoticeService noticeService;

    // ==========================================
    // 누구나(인증된 유저) 접근 가능한 조회 엔드포인트
    // ==========================================

    @GetMapping
    @Operation(summary = "공지사항 목록 조회", description = "공지사항 목록을 페이징하여 조회합니다. (일반 유저, 관리자 모두 가능)")
    public ResponseEntity<ApiResponseDto<Page<NoticeResponseDto>>> getAllNotices(Pageable pageable) {
        Page<NoticeResponseDto> notices = noticeService.getAllNotices(pageable);
        return ResponseEntity.ok(ApiResponseDto.success("공지사항 목록 조회 성공", notices));
    }

    @GetMapping("/{id}")
    @Operation(summary = "공지사항 상세 조회", description = "특정 공지사항을 상세 조회합니다. (일반 유저, 관리자 모두 가능)")
    public ResponseEntity<ApiResponseDto<NoticeResponseDto>> getNoticeDetail(@PathVariable Long id) {
        NoticeResponseDto notice = noticeService.getNoticeDetail(id);
        return ResponseEntity.ok(ApiResponseDto.success("공지사항 조회 성공", notice));
    }

    // ==========================================
    // 관리자(SUPER_ADMIN, ADMIN, CS_ADMIN) 전용 엔드포인트
    // ==========================================

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN')")
    @Operation(summary = "공지사항 작성", description = "관리자 권한으로 공지사항을 작성합니다.")
    public ResponseEntity<ApiResponseDto<NoticeResponseDto>> createNotice(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody NoticeRequestDto dto) {
        
        String adminEmail = jwt.getClaimAsString("email");
        NoticeResponseDto notice = noticeService.createNotice(adminEmail, dto);
        return ResponseEntity.ok(ApiResponseDto.success("공지사항이 작성되었습니다.", notice));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN')")
    @Operation(summary = "공지사항 수정", description = "관리자 권한으로 공지사항을 수정합니다.")
    public ResponseEntity<ApiResponseDto<NoticeResponseDto>> updateNotice(
            @PathVariable Long id,
            @Valid @RequestBody NoticeRequestDto dto) {
        
        NoticeResponseDto notice = noticeService.updateNotice(id, dto);
        return ResponseEntity.ok(ApiResponseDto.success("공지사항이 수정되었습니다.", notice));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN')")
    @Operation(summary = "공지사항 삭제", description = "관리자 권한으로 공지사항을 삭제합니다.")
    public ResponseEntity<ApiResponseDto<Void>> deleteNotice(@PathVariable Long id) {
        
        noticeService.deleteNotice(id);
        return ResponseEntity.ok(ApiResponseDto.success("공지사항이 삭제되었습니다.", null));
    }
}
