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

        java.util.Optional<InbodyRecord> existingRecordOpt = inbodyRecordRepository.findByUserAndMeasuredDate(user, dto.getMeasuredDate());

        if (existingRecordOpt.isPresent() && !dto.isForceUpdate()) {
            throw new MoaMoa.example.HealthAssistant.exception.DuplicateRecordException("해당 날짜에 이미 인바디 기록이 존재합니다. 덮어쓰시겠습니까?");
        }

        InbodyRecord inbodyRecord = existingRecordOpt.orElse(InbodyRecord.builder()
                        .user(user)
                        .measuredDate(dto.getMeasuredDate())
                        .build());

        // Update fields
        inbodyRecord.setWeight(dto.getWeight());
        inbodyRecord.setSkeletalMuscleMass(dto.getSkeletalMuscleMass());
        inbodyRecord.setBodyFatPercentage(dto.getBodyFatPercentage());
        inbodyRecord.setBasalMetabolicRate(dto.getBasalMetabolicRate());
        inbodyRecord.setBmi(dto.getBmi());
        inbodyRecord.setMemo(dto.getMemo());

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
