package com.phx.ei.admin.controller;

import com.phx.ei.admin.dto.AdminUserCreateRequest;
import com.phx.ei.admin.entity.AdminUser;
import com.phx.ei.admin.repository.AdminUserRepository;
import com.phx.ei.admin.service.CurrentAdminService;
import com.phx.ei.audit.entity.AdminAction;
import com.phx.ei.audit.service.AdminActionLogService;
import com.phx.ei.common.security.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminUserControllerTest {

    @Mock private AdminUserRepository adminUserRepository;
    @Mock private CurrentAdminService currentAdminService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AdminActionLogService adminActionLogService;

    @InjectMocks private AdminUserController controller;

    private final AdminUser admin = new AdminUser(UUID.randomUUID(), "root", "pw", Role.ADMIN);

    @Test
    void createAdmin_WritesAuditLog() {
        when(currentAdminService.getCurrentAdmin()).thenReturn(admin);
        when(adminUserRepository.findByUsername("mod1")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("secret")).thenReturn("hash");
        when(adminUserRepository.save(any(AdminUser.class))).thenAnswer(inv -> inv.getArgument(0));
        AdminUserCreateRequest request = new AdminUserCreateRequest();
        request.setUsername(" mod1 ");
        request.setPassword("secret");

        controller.createAdmin(request);

        verify(adminActionLogService).record(eq(admin), eq(AdminAction.ADMIN_CREATED), eq("ADMIN_USER"), any(UUID.class), eq("mod1"));
    }

    @Test
    void deleteAdmin_WritesAuditLogWithUsername() {
        UUID otherId = UUID.randomUUID();
        when(currentAdminService.getCurrentAdmin()).thenReturn(admin);
        when(adminUserRepository.existsById(otherId)).thenReturn(true);
        when(adminUserRepository.findById(otherId)).thenReturn(Optional.of(new AdminUser(otherId, "mod1", "pw", Role.ADMIN)));

        controller.deleteAdmin(otherId);

        verify(adminUserRepository).deleteById(otherId);
        verify(adminActionLogService).record(admin, AdminAction.ADMIN_DELETED, "ADMIN_USER", otherId, "mod1");
    }
}
