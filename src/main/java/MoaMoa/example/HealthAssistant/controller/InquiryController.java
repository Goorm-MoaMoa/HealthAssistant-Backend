package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.board.InquiryCommentRequestDto;
import MoaMoa.example.HealthAssistant.dto.board.InquiryCommentResponseDto;
import MoaMoa.example.HealthAssistant.dto.board.InquiryRequestDto;
import MoaMoa.example.HealthAssistant.dto.board.InquiryResponseDto;
import MoaMoa.example.HealthAssistant.service.board.InquiryService;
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
@RequestMapping("/api/inquiries")
@RequiredArgsConstructor
@Tag(name = "Inquiry", description = "문의 게시판 API")
public class InquiryController {

    private final InquiryService inquiryService;

    // ==========================================
    // 일반 이용자 전용 엔드포인트
    // ==========================================

    @PostMapping
    @Operation(summary = "문의글 작성", description = "이용자가 문의글을 작성합니다.")
    public ResponseEntity<ApiResponseDto<InquiryResponseDto>> createInquiry(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody InquiryRequestDto dto) {
        
        String email = jwt.getClaimAsString("email");
        InquiryResponseDto inquiry = inquiryService.createInquiry(email, dto);
        return ResponseEntity.ok(ApiResponseDto.success("문의글이 작성되었습니다.", inquiry));
    }

    @GetMapping("/me")
    @Operation(summary = "내 문의글 목록 조회", description = "이용자 본인이 작성한 문의글만 조회합니다.")
    public ResponseEntity<ApiResponseDto<Page<InquiryResponseDto>>> getMyInquiries(
            @AuthenticationPrincipal Jwt jwt,
            Pageable pageable) {
        
        String email = jwt.getClaimAsString("email");
        Page<InquiryResponseDto> inquiries = inquiryService.getMyInquiries(email, pageable);
        return ResponseEntity.ok(ApiResponseDto.success("내 문의 내역 조회 성공", inquiries));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "내 문의글 삭제", description = "이용자 본인이 작성한 문의글을 삭제합니다.")
    public ResponseEntity<ApiResponseDto<Void>> deleteMyInquiry(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {
        
        String email = jwt.getClaimAsString("email");
        inquiryService.deleteMyInquiry(email, id);
        return ResponseEntity.ok(ApiResponseDto.success("문의글이 삭제되었습니다.", null));
    }

    // ==========================================
    // 관리자(SUPER_ADMIN, ADMIN, CS_ADMIN) 전용 엔드포인트
    // ==========================================

    @GetMapping("/admin")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN')")
    @Operation(summary = "[관리자] 전체 문의글 조회", description = "관리자 권한으로 모든 유저의 문의글을 조회합니다.")
    public ResponseEntity<ApiResponseDto<Page<InquiryResponseDto>>> getAllInquiries(Pageable pageable) {
        
        Page<InquiryResponseDto> inquiries = inquiryService.getAllInquiries(pageable);
        return ResponseEntity.ok(ApiResponseDto.success("전체 문의 내역 조회 성공", inquiries));
    }

    @DeleteMapping("/admin/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN')")
    @Operation(summary = "[관리자] 문의글 삭제", description = "관리자 권한으로 불건전한 문의글 등을 강제 삭제합니다.")
    public ResponseEntity<ApiResponseDto<Void>> deleteInquiryAsAdmin(@PathVariable Long id) {
        
        inquiryService.deleteInquiryAsAdmin(id);
        return ResponseEntity.ok(ApiResponseDto.success("문의글이 관리자에 의해 삭제되었습니다.", null));
    }

    @PostMapping("/{id}/comments")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN')")
    @Operation(summary = "[관리자] 문의글 답변 작성", description = "관리자 권한으로 문의글에 답변(댓글)을 작성합니다.")
    public ResponseEntity<ApiResponseDto<InquiryCommentResponseDto>> addComment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody InquiryCommentRequestDto dto) {
        
        String adminEmail = jwt.getClaimAsString("email");
        InquiryCommentResponseDto comment = inquiryService.addComment(adminEmail, id, dto);
        return ResponseEntity.ok(ApiResponseDto.success("답변이 등록되었습니다.", comment));
    }

    @PutMapping("/admin/{id}/memo")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CS_ADMIN')")
    @Operation(summary = "[관리자] 문의글 내부 메모 수정", description = "관리자 권한으로 특정 문의글의 내부 메모를 수정합니다.")
    public ResponseEntity<ApiResponseDto<Void>> updateInquiryMemo(
            @PathVariable Long id,
            @Valid @RequestBody MoaMoa.example.HealthAssistant.dto.board.InquiryMemoRequestDto dto) {
        
        inquiryService.updateInquiryMemo(id, dto.getMemo());
        return ResponseEntity.ok(ApiResponseDto.success("내부 메모가 수정되었습니다.", null));
    }
}
