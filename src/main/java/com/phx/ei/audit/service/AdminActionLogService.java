package com.phx.ei.audit.service;

import com.phx.ei.admin.entity.AdminUser;
import com.phx.ei.audit.dto.AdminActionLogResponse;
import com.phx.ei.audit.entity.AdminAction;
import com.phx.ei.audit.entity.AdminActionLog;
import com.phx.ei.audit.repository.AdminActionLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminActionLogService {

    static final int MAX_LIMIT = 500;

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

    // shortcut: newest-first list with a size cap; real paging comes with plan item 5.
    public List<AdminActionLogResponse> latest(int limit) {
        int size = Math.max(1, Math.min(limit, MAX_LIMIT));
        return repository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, size)).stream()
                .map(log -> new AdminActionLogResponse(log.getId(), log.getAdminId(), log.getAdminUsername(),
                        log.getAction(), log.getTargetType(), log.getTargetId(), log.getNote(), log.getCreatedAt()))
                .toList();
    }
}
