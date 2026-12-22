package com.phx.ei.audit.service;

import com.phx.ei.admin.entity.AdminUser;
import com.phx.ei.audit.dto.AdminActionLogResponse;
import com.phx.ei.audit.entity.AdminAction;
import com.phx.ei.audit.entity.AdminActionLog;
import com.phx.ei.audit.repository.AdminActionLogRepository;
import lombok.RequiredArgsConstructor;
import com.phx.ei.common.dto.PageResponse;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminActionLogService {

    private final AdminActionLogRepository repository;

    public void record(AdminUser admin, AdminAction action, String targetType, Object targetId, String note) {
        AdminActionLog log = new AdminActionLog();
        log.setId(UUID.randomUUID());
        log.setAdminId(admin.getId());
        log.setAdminUsername(admin.getUsername());
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(String.valueOf(targetId));
        log.setNote(note);
        repository.save(log);
    }

    public PageResponse<AdminActionLogResponse> page(int page, int size) {
        return PageResponse.of(
                repository.findAll(PageResponse.pageable(page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")))),
                log -> new AdminActionLogResponse(log.getId(), log.getAdminId(), log.getAdminUsername(),
                        log.getAction(), log.getTargetType(), log.getTargetId(), log.getNote(), log.getCreatedAt()));
    }
}
