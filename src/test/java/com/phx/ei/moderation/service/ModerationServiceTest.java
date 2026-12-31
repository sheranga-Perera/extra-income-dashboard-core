package com.phx.ei.moderation.service;

import com.phx.ei.admin.entity.AdminUser;
import com.phx.ei.audit.entity.AdminAction;
import com.phx.ei.audit.service.AdminActionLogService;
import com.phx.ei.common.dto.PageResponse;
import com.phx.ei.common.security.Role;
import com.phx.ei.moderation.dto.ModerationReportResponse;
import com.phx.ei.moderation.repository.ModerationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ModerationServiceTest {

    @Mock private ModerationRepository moderationRepository;
    @Mock private AdminActionLogService adminActionLogService;

    @InjectMocks private ModerationService service;

    private AdminUser admin;
    private UUID reportId;
    private UUID jobId;
    private UUID reporterId;

    @BeforeEach
    void setUp() {
        admin = new AdminUser(UUID.randomUUID(), "admin", "pw", Role.ADMIN);
        reportId = UUID.randomUUID();
        jobId = UUID.randomUUID();
        reporterId = UUID.randomUUID();
    }

    private ModerationReportResponse report(String targetType, String status) {
        return new ModerationReportResponse(reportId, reporterId, "seeker@example.com", "Kasun",
                targetType, jobId, "Barista", "OPEN", "FAKE_JOB", "asks for a deposit", status,
                null, null, LocalDateTime.now(), null);
    }

    private HttpStatus statusOf(Runnable call) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, call::run);
        return HttpStatus.valueOf(ex.getStatusCode().value());
    }

    @Test
    void listReports_InvalidStatus_BadRequest() {
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(() -> service.listReports("bogus", 0, 20)));
    }

    @Test
    void listReports_NormalizesStatusAndClampsPage() {
        when(moderationRepository.countReports("OPEN")).thenReturn(250L);
        when(moderationRepository.findReports("OPEN", 200, PageResponse.MAX_SIZE)).thenReturn(List.of());

        var page = service.listReports(" open ", 2, 10_000);

        verify(moderationRepository).findReports("OPEN", 200, PageResponse.MAX_SIZE);
        assertEquals(250, page.totalElements());
        assertEquals(3, page.totalPages());
        assertEquals(2, page.page());
    }

    @Test
    void listReports_BlankStatusMeansAll() {
        service.listReports("", -1, 0);
        verify(moderationRepository).countReports(null);
        verify(moderationRepository).findReports(null, 0, 1);
    }

    @Test
    void resolve_NoteRequired() {
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(() -> service.resolve(reportId, "  ", false, admin)));
        verifyNoInteractions(moderationRepository, adminActionLogService);
    }

    @Test
    void resolve_NoteTooLong() {
        String note = "x".repeat(ModerationService.MAX_NOTE_LENGTH + 1);
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(() -> service.resolve(reportId, note, false, admin)));
    }

    @Test
    void resolve_MissingReport_NotFound() {
        when(moderationRepository.findReport(reportId)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND, statusOf(() -> service.resolve(reportId, "checked", false, admin)));
    }

    @Test
    void resolve_AlreadyDecided_Conflict() {
        when(moderationRepository.findReport(reportId)).thenReturn(Optional.of(report("JOB", "DISMISSED")));
        assertEquals(HttpStatus.CONFLICT, statusOf(() -> service.resolve(reportId, "checked", false, admin)));
        verify(moderationRepository, never()).closeReport(any(), any(), any(), any(), any());
    }

    @Test
    void resolve_HideJobOnNonJobReport_BadRequest() {
        when(moderationRepository.findReport(reportId)).thenReturn(Optional.of(report("COMPANY", "OPEN")));
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(() -> service.resolve(reportId, "checked", true, admin)));
        verify(moderationRepository, never()).closeReport(any(), any(), any(), any(), any());
    }

    @Test
    void resolve_WithoutHide_ClosesAndLogsOnce() {
        when(moderationRepository.findReport(reportId)).thenReturn(Optional.of(report("JOB", "OPEN")));
        when(moderationRepository.closeReport(eq(reportId), eq("RESOLVED"), eq("checked"), eq(admin.getId()), any()))
                .thenReturn(true);

        service.resolve(reportId, " checked ", false, admin);

        verify(adminActionLogService).record(admin, AdminAction.REPORT_RESOLVED, "REPORT", reportId, "checked");
        verify(moderationRepository, never()).hideJob(any(), any());
        verifyNoMoreInteractions(adminActionLogService);
        verify(moderationRepository).notifyReporter(eq(reporterId), eq("RESOLVED"), eq("checked"), any());
    }

    @Test
    void resolve_WithHide_HidesJobAndLogsBoth() {
        when(moderationRepository.findReport(reportId)).thenReturn(Optional.of(report("JOB", "OPEN")));
        when(moderationRepository.closeReport(eq(reportId), eq("RESOLVED"), anyString(), any(), any())).thenReturn(true);
        when(moderationRepository.hideJob(eq(jobId), any())).thenReturn(true);

        service.resolve(reportId, "scam confirmed", true, admin);

        verify(moderationRepository).hideJob(eq(jobId), any());
        verify(adminActionLogService).record(admin, AdminAction.REPORT_RESOLVED, "REPORT", reportId, "scam confirmed");
        verify(adminActionLogService).record(admin, AdminAction.JOB_HIDDEN, "JOB", jobId, "scam confirmed");
    }

    @Test
    void resolve_WithHide_JobGone_NotFound() {
        when(moderationRepository.findReport(reportId)).thenReturn(Optional.of(report("JOB", "OPEN")));
        when(moderationRepository.closeReport(eq(reportId), eq("RESOLVED"), anyString(), any(), any())).thenReturn(true);
        when(moderationRepository.hideJob(eq(jobId), any())).thenReturn(false);

        // The exception rolls back the whole @Transactional method (report stays OPEN, no audit rows).
        assertEquals(HttpStatus.NOT_FOUND, statusOf(() -> service.resolve(reportId, "scam", true, admin)));
    }

    @Test
    void resolve_ConcurrentDecision_Conflict() {
        when(moderationRepository.findReport(reportId)).thenReturn(Optional.of(report("JOB", "OPEN")));
        when(moderationRepository.closeReport(any(), any(), any(), any(), any())).thenReturn(false);

        assertEquals(HttpStatus.CONFLICT, statusOf(() -> service.resolve(reportId, "checked", false, admin)));
        verifyNoInteractions(adminActionLogService);
        verify(moderationRepository, never()).notifyReporter(any(), any(), any(), any());
    }

    @Test
    void dismiss_ClosesAndLogs() {
        when(moderationRepository.findReport(reportId)).thenReturn(Optional.of(report("INDIVIDUAL", "OPEN")));
        when(moderationRepository.closeReport(eq(reportId), eq("DISMISSED"), eq("not a violation"), eq(admin.getId()), any()))
                .thenReturn(true);

        service.dismiss(reportId, "not a violation", admin);

        verify(adminActionLogService).record(admin, AdminAction.REPORT_DISMISSED, "REPORT", reportId, "not a violation");
        verify(moderationRepository, never()).hideJob(any(), any());
        verify(moderationRepository).notifyReporter(eq(reporterId), eq("DISMISSED"), eq("not a violation"), any());
    }
}
