package MoaMoa.example.HealthAssistant.controller.record;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.record.InbodyRecordRequestDto;
import MoaMoa.example.HealthAssistant.dto.record.WearableSyncRequestDto;
import MoaMoa.example.HealthAssistant.service.record.InbodyService;
import MoaMoa.example.HealthAssistant.service.record.WearableService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/records")
@RequiredArgsConstructor
@Tag(name = "Record", description = "건강 데이터(웨어러블, 인바디) 기록 API")
public class RecordController {

    private final WearableService wearableService;
    private final InbodyService inbodyService;

    @PostMapping("/wearable/sync")
    @Operation(summary = "웨어러블 데이터 동기화", description = "Health Connect 등에서 가져온 웨어러블 데이터를 저장하거나 갱신합니다.")
    public ResponseEntity<ApiResponseDto<Void>> syncWearableData(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody WearableSyncRequestDto dto) {
        
        String email = jwt.getClaimAsString("email");
        wearableService.syncWearableData(email, dto);
        
        return ResponseEntity.ok(ApiResponseDto.success("웨어러블 데이터가 성공적으로 동기화되었습니다.", null));
    }

    @PostMapping("/inbody")
    @Operation(summary = "인바디 데이터 등록", description = "새로운 인바디 측정 결과를 저장합니다. (하루 1회 제한)")
    public ResponseEntity<ApiResponseDto<Void>> saveInbodyRecord(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody InbodyRecordRequestDto dto) {

        String email = jwt.getClaimAsString("email");
        inbodyService.saveInbodyRecord(email, dto);

        return ResponseEntity.ok(ApiResponseDto.success("인바디 데이터가 성공적으로 저장되었습니다.", null));
    }

    @GetMapping("/wearable")
    @Operation(summary = "웨어러블 데이터 조회", description = "나의 웨어러블 데이터 기록을 최신순으로 조회합니다.")
    public ResponseEntity<ApiResponseDto<java.util.List<MoaMoa.example.HealthAssistant.dto.record.WearableResponseDto>>> getWearableRecords(
            @AuthenticationPrincipal Jwt jwt) {
        
        String email = jwt.getClaimAsString("email");
        var records = wearableService.getWearableRecords(email);
        
        return ResponseEntity.ok(ApiResponseDto.success("웨어러블 데이터 조회 성공", records));
    }

    @GetMapping("/inbody")
    @Operation(summary = "인바디 데이터 조회", description = "나의 인바디 측정 기록을 최신순으로 조회합니다.")
    public ResponseEntity<ApiResponseDto<java.util.List<MoaMoa.example.HealthAssistant.dto.record.InbodyRecordResponseDto>>> getInbodyRecords(
            @AuthenticationPrincipal Jwt jwt) {
        
        String email = jwt.getClaimAsString("email");
        var records = inbodyService.getInbodyRecords(email);
        
        return ResponseEntity.ok(ApiResponseDto.success("인바디 데이터 조회 성공", records));
    }
}
