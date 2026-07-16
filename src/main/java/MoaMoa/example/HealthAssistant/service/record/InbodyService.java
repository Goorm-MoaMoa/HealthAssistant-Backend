package MoaMoa.example.HealthAssistant.service.record;

import MoaMoa.example.HealthAssistant.dto.record.InbodyRecordRequestDto;
import MoaMoa.example.HealthAssistant.entity.record.InbodyRecord;
import MoaMoa.example.HealthAssistant.entity.user.User;
import MoaMoa.example.HealthAssistant.repository.InbodyRecordRepository;
import MoaMoa.example.HealthAssistant.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class InbodyService {

    private final InbodyRecordRepository inbodyRecordRepository;
    private final UserRepository userRepository;

    public void saveInbodyRecord(String email, InbodyRecordRequestDto dto) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        // 인바디는 하루 1회만 등록 가능하다고 가정 (유니크 키 위반 방지)
        inbodyRecordRepository.findByUserAndMeasuredDate(user, dto.getMeasuredDate())
                .ifPresent(record -> {
                    throw new IllegalStateException("해당 날짜에 이미 인바디 기록이 존재합니다.");
                });

        InbodyRecord inbodyRecord = InbodyRecord.builder()
                .user(user)
                .measuredDate(dto.getMeasuredDate())
                .weight(dto.getWeight())
                .skeletalMuscleMass(dto.getSkeletalMuscleMass())
                .bodyFatPercentage(dto.getBodyFatPercentage())
                .basalMetabolicRate(dto.getBasalMetabolicRate())
                .bmi(dto.getBmi())
                .memo(dto.getMemo())
                .build();

        inbodyRecordRepository.save(inbodyRecord);
    }

    @Transactional(readOnly = true)
    public java.util.List<MoaMoa.example.HealthAssistant.dto.record.InbodyRecordResponseDto> getInbodyRecords(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다."));

        return inbodyRecordRepository.findAllByUserOrderByMeasuredDateDesc(user)
                .stream()
                .map(MoaMoa.example.HealthAssistant.dto.record.InbodyRecordResponseDto::fromEntity)
                .toList();
    }
}
