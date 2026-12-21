package com.phx.ei.audit.dto;

import com.phx.ei.audit.entity.AdminAction;

import java.time.LocalDateTime;
import java.util.UUID;

public record AdminActionLogResponse(
        UUID id,
        UUID adminId,
        String adminUsername,
        AdminAction action,
        String targetType,
        String targetId,
        String note,
        LocalDateTime createdAt
) {
}
