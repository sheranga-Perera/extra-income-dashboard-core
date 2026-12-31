package com.phx.ei.moderation.service;

import com.phx.ei.admin.entity.AdminUser;
import com.phx.ei.audit.entity.AdminAction;
import com.phx.ei.audit.service.AdminActionLogService;
import com.phx.ei.moderation.dto.ModerationReportResponse;
import com.phx.ei.moderation.repository.ModerationRepository;
import com.phx.ei.common.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ModerationService {

    static final int MAX_NOTE_LENGTH = 1000;
    private static final Set<String> STATUSES = Set.of("OPEN", "RESOLVED", "DISMISSED");

    private final ModerationRepository moderationRepository;
    private final AdminActionLogService adminActionLogService;

    public PageResponse<ModerationReportResponse> listReports(String status, int page, int size) {
        String normalized = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        if (normalized != null && !STATUSES.contains(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status must be OPEN, RESOLVED or DISMISSED");
        }
        Pageable pageable = PageResponse.pageable(page, size, Sort.unsorted());
        long total = moderationRepository.countReports(normalized);
        List<ModerationReportResponse> content = moderationRepository.findReports(
                normalized, (int) pageable.getOffset(), pageable.getPageSize());
        return PageResponse.of(new PageImpl<>(content, pageable, total), report -> report);
    }

    /** Report status, job hiding, audit and notification rows commit together or not at all. */
    @Transactional
    public ModerationReportResponse resolve(UUID reportId, String note, boolean hideJob, AdminUser admin) {
        String cleanNote = requireNote(note);
        ModerationReportResponse report = findOpenReport(reportId);
        if (hideJob && !"JOB".equals(report.targetType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only job reports can hide a job");
        }

        LocalDateTime now = LocalDateTime.now();
        close(reportId, "RESOLVED", cleanNote, admin, now);
        adminActionLogService.record(admin, AdminAction.REPORT_RESOLVED, "REPORT", reportId, cleanNote);
        if (hideJob) {
            if (!moderationRepository.hideJob(report.targetId(), now)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The reported job no longer exists");
            }
            adminActionLogService.record(admin, AdminAction.JOB_HIDDEN, "JOB", report.targetId(), cleanNote);
        }
        moderationRepository.notifyReporter(report.reporterUserId(), "RESOLVED", cleanNote, now);
        log.info("Report resolved: reportId={}, hideJob={}, adminId={}", reportId, hideJob, admin.getId());
        return reload(reportId);
    }

    @Transactional
    public ModerationReportResponse dismiss(UUID reportId, String note, AdminUser admin) {
        String cleanNote = requireNote(note);
        ModerationReportResponse report = findOpenReport(reportId);
        LocalDateTime now = LocalDateTime.now();
        close(reportId, "DISMISSED", cleanNote, admin, now);
        moderationRepository.notifyReporter(report.reporterUserId(), "DISMISSED", cleanNote, now);
        adminActionLogService.record(admin, AdminAction.REPORT_DISMISSED, "REPORT", reportId, cleanNote);
        log.info("Report dismissed: reportId={}, adminId={}", reportId, admin.getId());
        return reload(reportId);
    }

    private ModerationReportResponse findOpenReport(UUID reportId) {
        ModerationReportResponse report = moderationRepository.findReport(reportId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found"));
        if (!"OPEN".equals(report.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Report is already " + report.status().toLowerCase());
        }
        return report;
    }

    private void close(UUID reportId, String status, String note, AdminUser admin, LocalDateTime now) {
        if (!moderationRepository.closeReport(reportId, status, note, admin.getId(), now)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Report was already decided by another admin");
        }
    }

    private ModerationReportResponse reload(UUID reportId) {
        return moderationRepository.findReport(reportId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found"));
    }

    // A note is required so every decision in the audit log says why.
    private static String requireNote(String note) {
        String trimmed = note == null ? "" : note.trim();
        if (trimmed.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A note is required");
        }
        if (trimmed.length() > MAX_NOTE_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Note must be 1000 characters or fewer");
        }
        return trimmed;
    }
}
