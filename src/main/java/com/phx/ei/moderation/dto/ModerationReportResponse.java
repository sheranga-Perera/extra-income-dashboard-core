package com.phx.ei.moderation.dto;

import java.time.LocalDateTime;
import java.util.UUID;

/** A report from core's `reports` table with display info for the admin queue. */
public record ModerationReportResponse(
        UUID id,
        UUID reporterUserId,
        String reporterUsername,
        String reporterName,
        String targetType,
        UUID targetId,
        String targetLabel,
        String jobStatus,
        String reason,
        String details,
        String status,
        String resolutionNote,
        UUID resolvedByAdminId,
        LocalDateTime createdAt,
        LocalDateTime resolvedAt
) {
}
