package com.fundflow.investor.dto;

import com.fundflow.investor.ChecklistItem;
import com.fundflow.investor.FormField;
import com.fundflow.investor.InvestorType;
import com.fundflow.investor.KycStatus;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** {@code checklist} is filled in for Compliance only. */
public record InvestorResponse(
        UUID id,
        String legalName,
        String country,
        InvestorType investorType,
        Map<String, String> details,
        KycStatus kycStatus,
        String rejectReason,
        long version,
        List<FormField> fields,
        List<DocumentInfo> documents,
        List<OpenComment> openComments,
        List<ChecklistItem> checklist,
        List<String> confirmedChecklist) {

    public record DocumentInfo(String type, String label, String fileName, Long size, java.time.Instant uploadedAt) {}

    public record OpenComment(String field, String message) {
    }
}
