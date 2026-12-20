package com.phx.ei.audit.service;

import com.phx.ei.admin.entity.AdminUser;
import com.phx.ei.audit.entity.AdminAction;
import com.phx.ei.audit.entity.AdminActionLog;
import com.phx.ei.audit.repository.AdminActionLogRepository;
import com.phx.ei.common.security.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminActionLogServiceTest {

    @Mock private AdminActionLogRepository repository;
    @InjectMocks private AdminActionLogService service;

    @Test
    void record_CopiesAdminAndTarget() {
        AdminUser admin = new AdminUser(UUID.randomUUID(), "root", "pw", Role.ADMIN);
        UUID target = UUID.randomUUID();

        service.record(admin, AdminAction.JOB_HIDDEN, "JOB", target, "scam");

        ArgumentCaptor<AdminActionLog> saved = ArgumentCaptor.forClass(AdminActionLog.class);
        verify(repository).save(saved.capture());
        AdminActionLog log = saved.getValue();
        assertNotNull(log.getId());
        assertEquals(admin.getId(), log.getAdminId());
        assertEquals("root", log.getAdminUsername());
        assertEquals(AdminAction.JOB_HIDDEN, log.getAction());
        assertEquals("JOB", log.getTargetType());
        assertEquals(target.toString(), log.getTargetId());
        assertEquals("scam", log.getNote());
    }

    @Test
    void latest_ClampsLimit() {
        when(repository.findAllByOrderByCreatedAtDesc(any())).thenReturn(List.of());
        service.latest(100_000);
        verify(repository).findAllByOrderByCreatedAtDesc(PageRequest.of(0, AdminActionLogService.MAX_LIMIT));
        service.latest(0);
        verify(repository).findAllByOrderByCreatedAtDesc(PageRequest.of(0, 1));
    }
}
