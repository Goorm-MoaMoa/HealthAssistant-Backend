package MoaMoa.example.HealthAssistant.service.record;

import MoaMoa.example.HealthAssistant.dto.record.WearableSyncRequestDto;
import MoaMoa.example.HealthAssistant.entity.record.WearableMetric;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import MoaMoa.example.HealthAssistant.repository.WearableMetricRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class WearableService {

    private final WearableMetricRepository wearableMetricRepository;
    private final UserRepository userRepository;

    public void syncWearableData(String email, WearableSyncRequestDto dto) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        WearableMetric metric = wearableMetricRepository.findByUserAndRecordDate(user, dto.getRecordDate())
                .orElse(WearableMetric.builder()
                        .user(user)
                        .recordDate(dto.getRecordDate())
                        .build());

        // Update fields
        if (dto.getActiveCalories() != null) {
            metric.setActiveCalories(dto.getActiveCalories());
        }
        if (dto.getStepCount() != null) {
            metric.setStepCount(dto.getStepCount());
        }
        if (dto.getSleepDurationMinutes() != null) {
            metric.setSleepDurationMinutes(dto.getSleepDurationMinutes());
        }
        if (dto.getAvgHeartRate() != null) {
            metric.setAvgHeartRate(dto.getAvgHeartRate());
        }
        metric.setSyncedAt(LocalDateTime.now());

        wearableMetricRepository.save(metric);
    }

    @Transactional(readOnly = true)
    public java.util.List<MoaMoa.example.HealthAssistant.dto.record.WearableResponseDto> getWearableRecords(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        return wearableMetricRepository.findAllByUserOrderByRecordDateDesc(user)
                .stream()
                .map(MoaMoa.example.HealthAssistant.dto.record.WearableResponseDto::fromEntity)
                .toList();
    }
}
