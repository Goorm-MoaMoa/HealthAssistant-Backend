package MoaMoa.example.HealthAssistant.controller;

import MoaMoa.example.HealthAssistant.dto.ApiResponseDto;
import MoaMoa.example.HealthAssistant.dto.admin.MaintenanceScheduleDto;
import MoaMoa.example.HealthAssistant.service.admin.MaintenanceScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/maintenance-schedules")
@RequiredArgsConstructor
public class MaintenanceScheduleController {

    private final MaintenanceScheduleService service;

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'MONITORING_ADMIN')")
    public ApiResponseDto<List<MaintenanceScheduleDto>> getAll() {
        return ApiResponseDto.success(service.getAll());
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ApiResponseDto<MaintenanceScheduleDto> create(@RequestBody MaintenanceScheduleDto dto, Authentication authentication) {
        String adminEmail = authentication != null ? authentication.getName() : "system";
        return ApiResponseDto.success(service.create(dto, adminEmail));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ApiResponseDto<MaintenanceScheduleDto> update(@PathVariable Long id, @RequestBody MaintenanceScheduleDto dto) {
        return ApiResponseDto.success(service.update(id, dto));
    }
}
