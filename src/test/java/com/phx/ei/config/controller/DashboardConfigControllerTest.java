package com.phx.ei.config.controller;

import com.phx.ei.admin.entity.AdminUser;
import com.phx.ei.admin.service.CurrentAdminService;
import com.phx.ei.audit.entity.AdminAction;
import com.phx.ei.audit.service.AdminActionLogService;
import com.phx.ei.common.security.Role;
import com.phx.ei.config.dto.DashboardSettingRequest;
import com.phx.ei.config.entity.DashboardSetting;
import com.phx.ei.config.repository.DashboardSettingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DashboardConfigControllerTest {

    @Mock private DashboardSettingRepository dashboardSettingRepository;
    @Mock private CurrentAdminService currentAdminService;
    @Mock private AdminActionLogService adminActionLogService;

    @InjectMocks private DashboardConfigController controller;

    private final AdminUser admin = new AdminUser(UUID.randomUUID(), "root", "pw", Role.ADMIN);

    @Test
    void saveSetting_LogsKeyButNotValue() {
        when(currentAdminService.getCurrentAdmin()).thenReturn(admin);
        when(dashboardSettingRepository.findById("whatsapp_number")).thenReturn(Optional.empty());
        when(dashboardSettingRepository.save(any(DashboardSetting.class))).thenAnswer(inv -> inv.getArgument(0));
        DashboardSettingRequest request = new DashboardSettingRequest();
        request.setValue("+94770000000");

        controller.saveSetting(" WhatsApp_Number ", request);

        verify(adminActionLogService).record(admin, AdminAction.SETTING_SAVED, "SETTING", "whatsapp_number", null);
    }

    @Test
    void deleteSetting_WritesAuditLog() {
        when(currentAdminService.getCurrentAdmin()).thenReturn(admin);
        when(dashboardSettingRepository.existsById("whatsapp_number")).thenReturn(true);

        controller.deleteSetting("whatsapp_number");

        verify(dashboardSettingRepository).deleteById("whatsapp_number");
        verify(adminActionLogService).record(admin, AdminAction.SETTING_DELETED, "SETTING", "whatsapp_number", null);
    }
}
