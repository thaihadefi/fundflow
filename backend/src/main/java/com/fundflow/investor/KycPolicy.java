package com.fundflow.investor;

import java.util.List;

/**
 * What KYC means for one investor type (Strategy). {@link InvestorService} runs the same workflow
 * for every type; only the questions and the checks differ.
 */
public interface KycPolicy {

    record Document(String type, String label) {}

    List<Document> documents();

    InvestorType type();

    /** Questions asked in addition to legal name and country. All are required. */
    List<FormField> fields();

    List<ChecklistItem> checklist();
}
