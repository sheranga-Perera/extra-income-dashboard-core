package com.phx.ei.metadata.dto;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Arrays;

/** The core lookup tables admins manage. The table name is fixed here, never taken from the request. */
public enum MetadataKind {
    SECTORS("sectors", "company_sectors", "SECTOR"),
    CONTRACT_TYPES("contract-types", "job_contract_types", "CONTRACT_TYPE");

    private final String path;
    private final String table;
    private final String auditTarget;

    MetadataKind(String path, String table, String auditTarget) {
        this.path = path;
        this.table = table;
        this.auditTarget = auditTarget;
    }

    public String table() {
        return table;
    }

    public String auditTarget() {
        return auditTarget;
    }

    public static MetadataKind fromPath(String path) {
        return Arrays.stream(values())
                .filter(kind -> kind.path.equals(path))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown metadata list: " + path));
    }
}
