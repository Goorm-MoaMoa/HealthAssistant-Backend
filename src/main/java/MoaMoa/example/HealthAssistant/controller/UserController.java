package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.UserCreateRequestDto;
import MoaMoa.example.HealthAssistant.dto.UserResponseDto;
import MoaMoa.example.HealthAssistant.dto.UserUpdateRequestDto;
import MoaMoa.example.HealthAssistant.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Tag(name = "User", description = "유저 관리 API")
public class UserController {

    private final UserService userService;

    @GetMapping
    @Operation(summary = "전체 유저 조회", description = "등록된 모든 유저 목록을 조회합니다.")
    public ResponseEntity<ApiResponseDto<List<UserResponseDto>>> getAllUsers() {
        List<UserResponseDto> users = userService.getAllUsers();
        return ResponseEntity.ok(ApiResponseDto.success(users));
    }

    @GetMapping("/{id}")
    @Operation(summary = "유저 단건 조회", description = "유저 ID로 특정 유저를 조회합니다.")
    public ResponseEntity<ApiResponseDto<UserResponseDto>> getUserById(@PathVariable UUID id) {
        UserResponseDto user = userService.getUserById(id);
        return ResponseEntity.ok(ApiResponseDto.success(user));
    }

    @PostMapping
    @Operation(summary = "유저 생성", description = "새로운 유저를 등록합니다.")
    public ResponseEntity<ApiResponseDto<UserResponseDto>> createUser(
            @Valid @RequestBody UserCreateRequestDto dto) {
        UserResponseDto user = userService.createUser(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponseDto.created(user));
    }

    @PutMapping("/{id}")
    @Operation(summary = "유저 수정", description = "기존 유저 정보를 수정합니다.")
    public ResponseEntity<ApiResponseDto<UserResponseDto>> updateUser(
            @PathVariable UUID id,
            @Valid @RequestBody UserUpdateRequestDto dto) {
        UserResponseDto user = userService.updateUser(id, dto);
        return ResponseEntity.ok(ApiResponseDto.success("수정 완료", user));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "유저 삭제", description = "유저를 삭제합니다.")
    public ResponseEntity<ApiResponseDto<Void>> deleteUser(@PathVariable UUID id) {
        userService.deleteUser(id);
        return ResponseEntity.ok(ApiResponseDto.success("삭제 완료", null));
    }

    @GetMapping("/me")
    @Operation(summary = "내 정보 조회", description = "JWT 토큰을 기반으로 본인 정보를 조회합니다.")
    public ResponseEntity<ApiResponseDto<UserResponseDto>> getMyInfo(
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.oauth2.jwt.Jwt jwt) {
        
        String email = jwt.getClaimAsString("email");
        if (email == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(null);
        }
        
        UserResponseDto user = userService.getUserByEmail(email);
        return ResponseEntity.ok(ApiResponseDto.success(user));
    }
}