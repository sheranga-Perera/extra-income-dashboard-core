package com.phx.ei.moderation.dto;

import lombok.Data;

@Data
public class ReportDecisionRequest {
    private String note;
    /** Resolve only: also hide the reported job (JOB reports only). */
    private Boolean hideJob;
}
