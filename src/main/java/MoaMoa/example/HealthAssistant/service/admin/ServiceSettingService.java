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

    @Transactional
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
        String beforeStatus = wasMaintenanceEnabled ? "?쒖꽦?? : "鍮꾪솢?깊솕";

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
        String afterStatus = Boolean.TRUE.equals(updated.getMaintenanceEnabled()) ? "?쒖꽦?? : "鍮꾪솢?깊솕";

        // ?먮룞 媛먯궗 濡쒓렇 ?묒꽦
        AuditLogCreateRequestDto auditDto = new AuditLogCreateRequestDto();
        auditDto.setModuleCode("A-10");
        auditDto.setModuleName("?쒕퉬???ㅼ젙");
        auditDto.setActionType("?먭? 紐⑤뱶 ?ㅼ젙 蹂寃?);
        auditDto.setTargetType("?쒕퉬???ㅼ젙");
        auditDto.setTargetId("SERVICE-SETTING-1");
        auditDto.setTargetName("?좎?蹂댁닔 ?먭? 紐⑤뱶");
        auditDto.setBefore(beforeStatus);
        auditDto.setAfter(afterStatus);
        auditDto.setSummary("?먭? 紐⑤뱶: " + beforeStatus + " ??" + afterStatus);
        auditDto.setOperatorEmail(adminEmail);
        auditDto.setMemo(dto.getReason());

        auditLogService.recordLog(adminEmail, auditDto, "127.0.0.1", "Admin Server");

        if (!wasMaintenanceEnabled && Boolean.TRUE.equals(dto.getMaintenanceEnabled())) {
            try {
                NoticeRequestDto noticeDto = new NoticeRequestDto();
                noticeDto.setTitle(updated.getNoticeTitle() != null ? updated.getNoticeTitle() : "?쒖뒪???먭? ?덈궡");
                noticeDto.setContent(updated.getNoticeMessage() != null ? updated.getNoticeMessage() : "蹂대떎 ?섏? ?쒕퉬?ㅻ? ?쒓났?섍린 ?꾪빐 ?쒖뒪???먭???吏꾪뻾???덉젙?낅땲??");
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
                .timezone("(UTC+09:00) ?쒖슱")
                .reason("?뺢린 ?쒖뒪???먭?")
                .accessMode("?쇰? 湲곕뒫留??쒗븳")
                .restrictedFeature("肄붿묶 肄섑뀗痢?諛??몄떆?뚮┝")
                .noticeTitle("?쒖뒪???먭? ?덈궡")
                .noticeMessage("蹂대떎 ?섏? ?쒕퉬?ㅻ? ?쒓났?섍린 ?꾪빐 ?쒖뒪???먭???吏꾪뻾???덉젙?낅땲??")
                .recoveryMessage("?먭????꾨즺?섏뿀?듬땲?? 媛먯궗?⑸땲??")
                .updatedBy("system@admin.com")
                .build();
        return serviceSettingRepository.save(defaultSetting);
    }
}
