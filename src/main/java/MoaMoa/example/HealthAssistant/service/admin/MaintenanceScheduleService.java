package MoaMoa.example.HealthAssistant.service.admin;

import MoaMoa.example.HealthAssistant.dto.admin.MaintenanceScheduleDto;
import MoaMoa.example.HealthAssistant.entity.admin.MaintenanceSchedule;
import MoaMoa.example.HealthAssistant.repository.MaintenanceScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MaintenanceScheduleService {

    private final MaintenanceScheduleRepository repository;

    @Transactional(readOnly = true)
    public List<MaintenanceScheduleDto> getAll() {
        return repository.findAllByOrderByCreatedAtDesc().stream()
                .map(MaintenanceScheduleDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional
    public MaintenanceScheduleDto create(MaintenanceScheduleDto dto, String adminEmail) {
        MaintenanceSchedule entity = MaintenanceSchedule.builder()
                .date(dto.getDate())
                .startTime(dto.getStartTime())
                .endTime(dto.getEndTime())
                .memo(dto.getMemo())
                .status(dto.getStatus() != null ? dto.getStatus() : "SCHEDULED")
                .createdBy(adminEmail)
                .createdAt(LocalDateTime.now())
                .build();
        
        MaintenanceSchedule saved = repository.save(entity);
        return MaintenanceScheduleDto.fromEntity(saved);
    }

    @Transactional
    public MaintenanceScheduleDto update(Long id, MaintenanceScheduleDto dto) {
        MaintenanceSchedule entity = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Schedule not found"));
                
        if (dto.getDate() != null) entity.setDate(dto.getDate());
        if (dto.getStartTime() != null) entity.setStartTime(dto.getStartTime());
        if (dto.getEndTime() != null) entity.setEndTime(dto.getEndTime());
        if (dto.getMemo() != null) entity.setMemo(dto.getMemo());
        if (dto.getStatus() != null) entity.setStatus(dto.getStatus());
        
        MaintenanceSchedule updated = repository.save(entity);
        return MaintenanceScheduleDto.fromEntity(updated);
    }
}
