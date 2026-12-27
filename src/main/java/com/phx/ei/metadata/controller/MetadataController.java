package com.phx.ei.metadata.controller;

import com.phx.ei.admin.service.CurrentAdminService;
import com.phx.ei.metadata.dto.MetadataItemRequest;
import com.phx.ei.metadata.dto.MetadataItemResponse;
import com.phx.ei.metadata.dto.MetadataKind;
import com.phx.ei.metadata.service.MetadataService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** {kind} is "sectors" or "contract-types". Admin-only (SecurityConfig: anyRequest hasRole ADMIN). */
@RestController
@RequestMapping("/admin/metadata/{kind}")
@RequiredArgsConstructor
public class MetadataController {

    private final MetadataService metadataService;
    private final CurrentAdminService currentAdminService;

    @GetMapping
    public ResponseEntity<List<MetadataItemResponse>> list(@PathVariable String kind) {
        currentAdminService.getCurrentAdmin();
        return ResponseEntity.ok(metadataService.list(MetadataKind.fromPath(kind)));
    }

    @PostMapping
    public ResponseEntity<MetadataItemResponse> add(@PathVariable String kind, @RequestBody(required = false) MetadataItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(metadataService.add(
                MetadataKind.fromPath(kind), request == null ? null : request.name(), currentAdminService.getCurrentAdmin()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<MetadataItemResponse> rename(
            @PathVariable String kind, @PathVariable long id, @RequestBody(required = false) MetadataItemRequest request) {
        return ResponseEntity.ok(metadataService.rename(
                MetadataKind.fromPath(kind), id, request == null ? null : request.name(), currentAdminService.getCurrentAdmin()));
    }

    @PostMapping("/{id}/move")
    public ResponseEntity<List<MetadataItemResponse>> move(
            @PathVariable String kind, @PathVariable long id, @RequestParam("direction") String direction) {
        return ResponseEntity.ok(metadataService.move(MetadataKind.fromPath(kind), id, direction, currentAdminService.getCurrentAdmin()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<MetadataItemResponse> hide(@PathVariable String kind, @PathVariable long id) {
        return ResponseEntity.ok(metadataService.hide(MetadataKind.fromPath(kind), id, currentAdminService.getCurrentAdmin()));
    }

    @PostMapping("/{id}/restore")
    public ResponseEntity<MetadataItemResponse> restore(@PathVariable String kind, @PathVariable long id) {
        return ResponseEntity.ok(metadataService.restore(MetadataKind.fromPath(kind), id, currentAdminService.getCurrentAdmin()));
    }
}
