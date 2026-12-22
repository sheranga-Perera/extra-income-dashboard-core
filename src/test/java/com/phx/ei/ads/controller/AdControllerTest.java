package com.phx.ei.ads.controller;

import com.phx.ei.ads.dto.AdRequestCreate;
import com.phx.ei.ads.dto.AdRequestResponse;
import com.phx.ei.ads.entity.AdRequest;
import com.phx.ei.ads.entity.AdStatus;
import com.phx.ei.ads.repository.AdRequestRepository;
import com.phx.ei.admin.entity.AdminUser;
import com.phx.ei.admin.service.CurrentAdminService;
import com.phx.ei.audit.entity.AdminAction;
import com.phx.ei.audit.service.AdminActionLogService;
import com.phx.ei.common.dto.PageResponse;
import com.phx.ei.common.security.Role;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdControllerTest {

    @Mock
    private AdRequestRepository adRequestRepository;

    @Mock
    private CurrentAdminService currentAdminService;

    @Mock
    private AdminActionLogService adminActionLogService;

    @InjectMocks
    private AdController adController;

    @Test
    void createRequest_ValidRequest_SavesAndReturnsResponse() {
        AdRequestCreate request = new AdRequestCreate();
        request.setCompanyName(" Acme ");
        request.setContactPerson(" Alex ");
        request.setContactEmail(" alex@acme.com ");
        request.setAdTitle(" Title ");
        request.setAdDescription(" Desc ");
        request.setAdType(" Video ");
        request.setViewsPerDay(10);

        when(adRequestRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ResponseEntity<AdRequestResponse> response = adController.createRequest(request);

        AdRequestResponse body = response.getBody();
        assertNotNull(body);
        assertNotNull(body.getId());
        assertEquals("Acme", body.getCompanyName());
        assertEquals("Alex", body.getContactPerson());
        assertEquals("alex@acme.com", body.getContactEmail());
        assertEquals("Title", body.getAdTitle());
        assertEquals("Desc", body.getAdDescription());
        assertEquals("Video", body.getAdType());
        assertEquals(AdStatus.PENDING, body.getStatus());
    }

    @Test
    void createRequest_MissingRequiredFields_Throws() {
        AdRequestCreate request = new AdRequestCreate();
        request.setCompanyName("Acme");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> adController.createRequest(request));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void listRequests_WithStatus_UsesStatusQuery() {
        when(currentAdminService.getCurrentAdmin())
                .thenReturn(new AdminUser(UUID.randomUUID(), "admin", "pw", Role.ADMIN));
        when(adRequestRepository.findByStatus(eq(AdStatus.PENDING), any(Pageable.class)))
                .thenAnswer(call -> new PageImpl<>(List.of(), call.getArgument(1), 0));

        ResponseEntity<PageResponse<AdRequestResponse>> response = adController.listRequests(AdStatus.PENDING, 0, 20);

        assertNotNull(response.getBody());
        verify(adRequestRepository).findByStatus(eq(AdStatus.PENDING), any(Pageable.class));
        verify(adRequestRepository, never()).findAll(any(Pageable.class));
    }

    @Test
    void listRequests_AllStatuses_PagedNewestFirst() {
        when(currentAdminService.getCurrentAdmin())
                .thenReturn(new AdminUser(UUID.randomUUID(), "admin", "pw", Role.ADMIN));
        when(adRequestRepository.findAll(any(Pageable.class)))
                .thenAnswer(call -> new PageImpl<>(List.of(), call.getArgument(0), 45));

        var body = adController.listRequests(null, 1, 20).getBody();

        verify(adRequestRepository).findAll(PageRequest.of(1, 20,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"))));
        assertEquals(45, body.totalElements());
        assertEquals(3, body.totalPages());
    }

    @Test
    void approveRequest_AlreadyApproved_ReturnsUnchanged() {
        when(currentAdminService.getCurrentAdmin())
                .thenReturn(new AdminUser(UUID.randomUUID(), "admin", "pw", Role.ADMIN));

        AdRequest adRequest = new AdRequest();
        adRequest.setId(UUID.randomUUID());
        adRequest.setCompanyName("Acme");
        adRequest.setContactPerson("Alex");
        adRequest.setContactEmail("alex@acme.com");
        adRequest.setAdTitle("Title");
        adRequest.setAdDescription("Desc");
        adRequest.setAdType("Video");
        adRequest.setStatus(AdStatus.APPROVED);

        when(adRequestRepository.findById(adRequest.getId())).thenReturn(Optional.of(adRequest));

        ResponseEntity<AdRequestResponse> response = adController.approveRequest(adRequest.getId(), null);

        assertEquals(AdStatus.APPROVED, response.getBody().getStatus());
        verify(adRequestRepository, never()).save(any());
        verifyNoInteractions(adminActionLogService);
    }

    private AdRequest pendingAd() {
        AdRequest adRequest = new AdRequest();
        adRequest.setId(UUID.randomUUID());
        adRequest.setCompanyName("Acme");
        adRequest.setContactPerson("Alex");
        adRequest.setContactEmail("alex@acme.com");
        adRequest.setAdTitle("Title");
        adRequest.setAdDescription("Desc");
        adRequest.setAdType("Video");
        adRequest.setStatus(AdStatus.PENDING);
        return adRequest;
    }

    @Test
    void approveRequest_Pending_ApprovesAndWritesAuditLog() {
        AdminUser admin = new AdminUser(UUID.randomUUID(), "admin", "pw", Role.ADMIN);
        when(currentAdminService.getCurrentAdmin()).thenReturn(admin);
        AdRequest adRequest = pendingAd();
        when(adRequestRepository.findById(adRequest.getId())).thenReturn(Optional.of(adRequest));
        when(adRequestRepository.save(adRequest)).thenReturn(adRequest);

        adController.approveRequest(adRequest.getId(), null);

        assertEquals(AdStatus.APPROVED, adRequest.getStatus());
        verify(adminActionLogService).record(admin, AdminAction.AD_APPROVED, "AD_REQUEST", adRequest.getId(), "Title");
    }

    @Test
    void rejectRequest_WritesAuditLog() {
        AdminUser admin = new AdminUser(UUID.randomUUID(), "admin", "pw", Role.ADMIN);
        when(currentAdminService.getCurrentAdmin()).thenReturn(admin);
        AdRequest adRequest = pendingAd();
        when(adRequestRepository.findById(adRequest.getId())).thenReturn(Optional.of(adRequest));
        when(adRequestRepository.save(adRequest)).thenReturn(adRequest);

        adController.rejectRequest(adRequest.getId());

        assertEquals(AdStatus.REJECTED, adRequest.getStatus());
        verify(adminActionLogService).record(admin, AdminAction.AD_REJECTED, "AD_REQUEST", adRequest.getId(), "Title");
    }

    @Test
    void discontinueRequest_ApprovedAd_SavesDiscontinuedStatus() {
        when(currentAdminService.getCurrentAdmin())
                .thenReturn(new AdminUser(UUID.randomUUID(), "admin", "pw", Role.ADMIN));

        AdRequest adRequest = new AdRequest();
        adRequest.setId(UUID.randomUUID());
        adRequest.setCompanyName("Acme");
        adRequest.setContactPerson("Alex");
        adRequest.setContactEmail("alex@acme.com");
        adRequest.setAdTitle("Title");
        adRequest.setAdDescription("Desc");
        adRequest.setAdType("Video");
        adRequest.setStatus(AdStatus.APPROVED);

        when(adRequestRepository.findById(adRequest.getId())).thenReturn(Optional.of(adRequest));
        when(adRequestRepository.save(adRequest)).thenReturn(adRequest);

        ResponseEntity<AdRequestResponse> response = adController.discontinueRequest(adRequest.getId());

        assertNotNull(response.getBody());
        assertEquals(AdStatus.DISCONTINUED, response.getBody().getStatus());
        verify(adRequestRepository).save(adRequest);
        verify(adminActionLogService).record(any(AdminUser.class), eq(AdminAction.AD_DISCONTINUED), eq("AD_REQUEST"), eq(adRequest.getId()), eq("Title"));
    }
}
