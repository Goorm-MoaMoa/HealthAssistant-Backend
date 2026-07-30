package MoaMoa.example.HealthAssistant.service.admin;

import MoaMoa.example.HealthAssistant.dto.admin.AuditLogCreateRequestDto;
import MoaMoa.example.HealthAssistant.dto.admin.ServiceSettingDto;
import MoaMoa.example.HealthAssistant.dto.admin.ServiceSettingUpdateRequestDto;
import MoaMoa.example.HealthAssistant.entity.admin.ServiceSetting;
import MoaMoa.example.HealthAssistant.repository.ServiceSettingRepository;
import MoaMoa.example.HealthAssistant.service.board.NoticeService;
import MoaMoa.example.HealthAssistant.dto.board.NoticeRequestDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ServiceSettingService {

    private final ServiceSettingRepository serviceSettingRepository;
    private final AuditLogService auditLogService;
    private final NoticeService noticeService;

    @Transactional(readOnly = true)
    public ServiceSettingDto getSetting() {
        ServiceSetting setting = serviceSettingRepository.findTopByOrderBySettingIdDesc()
                .orElseGet(this::createDefaultSetting);
        return ServiceSettingDto.fromEntity(setting);
    }

    @Transactional
    public ServiceSettingDto updateSetting(String adminEmail, ServiceSettingUpdateRequestDto dto) {
        ServiceSetting setting = serviceSettingRepository.findTopByOrderBySettingIdDesc()
                .orElseGet(this::createDefaultSetting);

        boolean wasMaintenanceEnabled = Boolean.TRUE.equals(setting.getMaintenanceEnabled());
        String beforeStatus = wasMaintenanceEnabled ? "활성화" : "비활성화";

        if (dto.getMaintenanceEnabled() != null) setting.setMaintenanceEnabled(dto.getMaintenanceEnabled());
        if (dto.getMaintenanceDate() != null) setting.setMaintenanceDate(dto.getMaintenanceDate());
        if (dto.getStartTime() != null) setting.setStartTime(dto.getStartTime());
        if (dto.getEndTime() != null) setting.setEndTime(dto.getEndTime());
        if (dto.getTimezone() != null) setting.setTimezone(dto.getTimezone());
        if (dto.getReason() != null) setting.setReason(dto.getReason());
        if (dto.getAccessMode() != null) setting.setAccessMode(dto.getAccessMode());
        if (dto.getRestrictedFeature() != null) setting.setRestrictedFeature(dto.getRestrictedFeature());
        if (dto.getNoticeTitle() != null) setting.setNoticeTitle(dto.getNoticeTitle());
        if (dto.getNoticeMessage() != null) setting.setNoticeMessage(dto.getNoticeMessage());
        if (dto.getRecoveryMessage() != null) setting.setRecoveryMessage(dto.getRecoveryMessage());
        setting.setUpdatedBy(adminEmail);

        ServiceSetting updated = serviceSettingRepository.save(setting);
        String afterStatus = Boolean.TRUE.equals(updated.getMaintenanceEnabled()) ? "활성화" : "비활성화";

        // 자동 감사 로그 작성
        AuditLogCreateRequestDto auditDto = new AuditLogCreateRequestDto();
        auditDto.setModuleCode("A-10");
        auditDto.setModuleName("서비스 설정");
        auditDto.setActionType("점검 모드 설정 변경");
        auditDto.setTargetType("서비스 설정");
        auditDto.setTargetId("SERVICE-SETTING-1");
        auditDto.setTargetName("유지보수 점검 모드");
        auditDto.setBefore(beforeStatus);
        auditDto.setAfter(afterStatus);
        auditDto.setSummary("점검 모드: " + beforeStatus + " → " + afterStatus);
        auditDto.setOperatorEmail(adminEmail);
        auditDto.setMemo(dto.getReason());

        auditLogService.recordLog(adminEmail, auditDto, "127.0.0.1", "Admin Server");

        if (!wasMaintenanceEnabled && Boolean.TRUE.equals(dto.getMaintenanceEnabled())) {
            try {
                NoticeRequestDto noticeDto = new NoticeRequestDto();
                noticeDto.setTitle(updated.getNoticeTitle() != null ? updated.getNoticeTitle() : "시스템 점검 안내");
                noticeDto.setContent(updated.getNoticeMessage() != null ? updated.getNoticeMessage() : "보다 나은 서비스를 제공하기 위해 시스템 점검이 진행될 예정입니다.");
                noticeService.createNotice(adminEmail, noticeDto);
            } catch (Exception e) {
                log.error("Failed to create maintenance notice", e);
            }
        }

        log.info("Service Setting updated by {}: maintenanceEnabled={}", adminEmail, updated.getMaintenanceEnabled());
        return ServiceSettingDto.fromEntity(updated);
    }

    private ServiceSetting createDefaultSetting() {
        ServiceSetting defaultSetting = ServiceSetting.builder()
                .maintenanceEnabled(false)
                .maintenanceDate("2025-05-20")
                .startTime("09:00")
                .endTime("12:00")
                .timezone("(UTC+09:00) 서울")
                .reason("정기 시스템 점검")
                .accessMode("일부 기능만 제한")
                .restrictedFeature("코칭 콘텐츠 및 푸시알림")
                .noticeTitle("시스템 점검 안내")
                .noticeMessage("보다 나은 서비스를 제공하기 위해 시스템 점검이 진행될 예정입니다.")
                .recoveryMessage("점검이 완료되었습니다. 감사합니다.")
                .updatedBy("system@admin.com")
                .build();
        return serviceSettingRepository.save(defaultSetting);
    }
}
