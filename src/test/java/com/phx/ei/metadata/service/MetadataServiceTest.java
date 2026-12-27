package com.phx.ei.metadata.service;

import com.phx.ei.admin.entity.AdminUser;
import com.phx.ei.audit.entity.AdminAction;
import com.phx.ei.audit.service.AdminActionLogService;
import com.phx.ei.common.security.Role;
import com.phx.ei.metadata.dto.MetadataItemResponse;
import com.phx.ei.metadata.dto.MetadataKind;
import com.phx.ei.metadata.repository.MetadataRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MetadataServiceTest {

    private static final MetadataKind KIND = MetadataKind.SECTORS;

    @Mock private MetadataRepository repository;
    @Mock private AdminActionLogService adminActionLogService;
    @InjectMocks private MetadataService service;

    private final AdminUser admin = new AdminUser(UUID.randomUUID(), "admin", "pw", Role.ADMIN);

    private static MetadataItemResponse item(long id, String name, int order, boolean hidden) {
        return new MetadataItemResponse(id, name, order, hidden);
    }

    private static HttpStatus status(Runnable call) {
        return HttpStatus.valueOf(assertThrows(ResponseStatusException.class, call::run).getStatusCode().value());
    }

    @Test
    void add_TrimsAppendsAtEndAndLogs() {
        when(repository.findByNameIgnoreCase(KIND, "Fishing and boats")).thenReturn(Optional.empty());
        when(repository.maxDisplayOrder(KIND)).thenReturn(210);
        when(repository.insert(KIND, "Fishing and boats", 220)).thenReturn(5L);
        when(repository.findById(KIND, 5L)).thenReturn(Optional.of(item(5, "Fishing and boats", 220, false)));

        assertEquals("Fishing and boats", service.add(KIND, "  Fishing   and boats ", admin).name());
        verify(adminActionLogService).record(admin, AdminAction.METADATA_ADDED, "SECTOR", 5L, "Fishing and boats");
    }

    @Test
    void add_RejectsBlankLongAndDuplicate() {
        assertEquals(HttpStatus.BAD_REQUEST, status(() -> service.add(KIND, "   ", admin)));
        assertEquals(HttpStatus.BAD_REQUEST, status(() -> service.add(KIND, "x".repeat(256), admin)));
        when(repository.findByNameIgnoreCase(KIND, "retail")).thenReturn(Optional.of(item(1, "Retail", 10, false)));
        assertEquals(HttpStatus.CONFLICT, status(() -> service.add(KIND, "retail", admin)));
        verify(repository, never()).insert(any(), anyString(), anyInt());
        verifyNoInteractions(adminActionLogService);
    }

    @Test
    void add_HiddenNameIsRestored() {
        when(repository.findByNameIgnoreCase(KIND, "Retail")).thenReturn(Optional.of(item(1, "Retail", 10, true)));
        when(repository.findById(KIND, 1L)).thenReturn(Optional.of(item(1, "Retail", 10, true)), Optional.of(item(1, "Retail", 10, false)));

        assertFalse(service.add(KIND, "Retail", admin).hidden());
        verify(repository).setHidden(KIND, 1L, false);
        verify(repository, never()).insert(any(), anyString(), anyInt());
        verify(adminActionLogService).record(admin, AdminAction.METADATA_RESTORED, "SECTOR", 1L, "Retail");
    }

    @Test
    void rename_ChecksOtherNamesAndLogsOldAndNew() {
        when(repository.findById(KIND, 1L)).thenReturn(Optional.of(item(1, "IT", 10, false)), Optional.of(item(1, "Information technology", 10, false)));
        when(repository.findByNameIgnoreCase(KIND, "Information technology")).thenReturn(Optional.empty());

        service.rename(KIND, 1L, "Information technology", admin);
        verify(repository).rename(KIND, 1L, "Information technology");
        verify(adminActionLogService).record(admin, AdminAction.METADATA_UPDATED, "SECTOR", 1L,
                "Renamed \"IT\" to \"Information technology\"");
    }

    @Test
    void rename_DuplicateOrMissingFails() {
        when(repository.findById(KIND, 1L)).thenReturn(Optional.of(item(1, "IT", 10, false)));
        when(repository.findByNameIgnoreCase(KIND, "Retail")).thenReturn(Optional.of(item(2, "Retail", 20, true)));
        assertEquals(HttpStatus.CONFLICT, status(() -> service.rename(KIND, 1L, "Retail", admin)));
        when(repository.findById(KIND, 9L)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND, status(() -> service.rename(KIND, 9L, "Anything", admin)));
        verify(repository, never()).rename(any(), anyLong(), anyString());
    }

    @Test
    void rename_CaseOnlyChangeAllowed() {
        when(repository.findById(KIND, 1L)).thenReturn(Optional.of(item(1, "retail", 10, false)));
        when(repository.findByNameIgnoreCase(KIND, "Retail")).thenReturn(Optional.of(item(1, "retail", 10, false)));
        service.rename(KIND, 1L, "Retail", admin);
        verify(repository).rename(KIND, 1L, "Retail");
    }

    @Test
    void move_SwapsWithVisibleNeighbourAndRenumbers() {
        // Hidden B sits between A and C: moving C up lands it above A.
        when(repository.findAll(KIND)).thenReturn(List.of(
                item(1, "A", 10, false), item(2, "B", 15, true), item(3, "C", 20, false), item(4, "D", 20, false)));

        service.move(KIND, 3L, "up", admin);
        verify(repository).setDisplayOrder(KIND, 3L, 10);
        verify(repository).setDisplayOrder(KIND, 1L, 20);
        verify(repository).setDisplayOrder(KIND, 4L, 30);
        verify(repository, never()).setDisplayOrder(eq(KIND), eq(2L), anyInt());
        verify(adminActionLogService).record(admin, AdminAction.METADATA_UPDATED, "SECTOR", 3L, "Moved \"C\" up to position 1");
    }

    @Test
    void move_AtEdgeIsNoOpAndBadInputFails() {
        when(repository.findAll(KIND)).thenReturn(List.of(item(1, "A", 10, false), item(2, "B", 20, true)));
        service.move(KIND, 1L, "up", admin);
        service.move(KIND, 1L, "down", admin);
        verify(repository, never()).setDisplayOrder(any(), anyLong(), anyInt());
        verifyNoInteractions(adminActionLogService);

        assertEquals(HttpStatus.BAD_REQUEST, status(() -> service.move(KIND, 1L, "left", admin)));
        when(repository.findById(KIND, 2L)).thenReturn(Optional.of(item(2, "B", 20, true)));
        assertEquals(HttpStatus.BAD_REQUEST, status(() -> service.move(KIND, 2L, "up", admin)));
    }

    @Test
    void hideAndRestore_LogOnlyRealChanges() {
        when(repository.findById(KIND, 1L)).thenReturn(
                Optional.of(item(1, "Retail", 10, false)), Optional.of(item(1, "Retail", 10, true)), // hide
                Optional.of(item(1, "Retail", 10, true)));                                            // hide again: no-op
        assertTrue(service.hide(KIND, 1L, admin).hidden());
        assertTrue(service.hide(KIND, 1L, admin).hidden());
        verify(repository, times(1)).setHidden(KIND, 1L, true);
        verify(adminActionLogService, times(1)).record(admin, AdminAction.METADATA_HIDDEN, "SECTOR", 1L, "Retail");
    }

    @Test
    void kind_UnknownPathIs404() {
        assertEquals(MetadataKind.CONTRACT_TYPES, MetadataKind.fromPath("contract-types"));
        assertEquals(HttpStatus.NOT_FOUND, status(() -> MetadataKind.fromPath("company_sectors; DROP TABLE x")));
    }
}
