package com.phx.ei.moderation.controller;

import com.phx.ei.common.dto.PageResponse;
import com.phx.ei.admin.service.CurrentAdminService;
import com.phx.ei.audit.dto.AdminActionLogResponse;
import com.phx.ei.audit.service.AdminActionLogService;
import com.phx.ei.moderation.dto.ModerationReportResponse;
import com.phx.ei.moderation.dto.ReportDecisionRequest;
import com.phx.ei.moderation.service.ModerationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/moderation")
@RequiredArgsConstructor
public class ModerationController {

    private final ModerationService moderationService;
    private final AdminActionLogService adminActionLogService;
    private final CurrentAdminService currentAdminService;

    @GetMapping("/reports")
    public ResponseEntity<PageResponse<ModerationReportResponse>> listReports(
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "" + PageResponse.DEFAULT_SIZE) int size
    ) {
        currentAdminService.getCurrentAdmin();
        return ResponseEntity.ok(moderationService.listReports(status, page, size));
    }

    @PatchMapping("/reports/{id}/resolve")
    public ResponseEntity<ModerationReportResponse> resolve(
            @PathVariable UUID id,
            @RequestBody(required = false) ReportDecisionRequest request
    ) {
        boolean hideJob = request != null && Boolean.TRUE.equals(request.getHideJob());
        return ResponseEntity.ok(moderationService.resolve(
                id, request == null ? null : request.getNote(), hideJob, currentAdminService.getCurrentAdmin()));
    }

    @PatchMapping("/reports/{id}/dismiss")
    public ResponseEntity<ModerationReportResponse> dismiss(
            @PathVariable UUID id,
            @RequestBody(required = false) ReportDecisionRequest request
    ) {
        return ResponseEntity.ok(moderationService.dismiss(
                id, request == null ? null : request.getNote(), currentAdminService.getCurrentAdmin()));
    }

    @GetMapping("/logs")
    public ResponseEntity<PageResponse<AdminActionLogResponse>> listLogs(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "" + PageResponse.DEFAULT_SIZE) int size
    ) {
        currentAdminService.getCurrentAdmin();
        return ResponseEntity.ok(adminActionLogService.page(page, size));
    }
}
