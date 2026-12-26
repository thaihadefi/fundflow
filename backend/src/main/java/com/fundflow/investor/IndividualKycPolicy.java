package com.fundflow.investor;

import com.fundflow.investor.FormField.Kind;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class IndividualKycPolicy implements KycPolicy {

    @Override
    public List<Document> documents() {
        return List.of(new Document("PHOTO_ID", "Government-issued photo ID"),
                new Document("PROOF_OF_ADDRESS", "Proof of address"));
    }

    @Override
    public InvestorType type() {
        return InvestorType.INDIVIDUAL;
    }

    @Override
    public List<FormField> fields() {
        return List.of(
                new FormField("dateOfBirth", "Date of birth", Kind.DATE),
                new FormField("occupation", "Occupation", Kind.TEXT),
                new FormField("sourceOfFunds", "Source of funds", Kind.TEXT));
    }

    @Override
    public List<ChecklistItem> checklist() {
        return List.of(
                new ChecklistItem("IDENTITY", "Identity verified"),
                new ChecklistItem("SANCTIONS", "Not on a sanctions list"),
                new ChecklistItem("SOURCE_OF_FUNDS", "Source of funds is plausible"));
    }
}
