package com.fundflow.investor;

import com.fundflow.investor.FormField.Kind;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class InstitutionKycPolicy implements KycPolicy {

    @Override
    public List<Document> documents() {
        return List.of(new Document("INCORPORATION", "Certificate of incorporation"),
                new Document("OWNER_ID", "Photo ID of each beneficial owner"));
    }

    @Override
    public InvestorType type() {
        return InvestorType.INSTITUTION;
    }

    @Override
    public List<FormField> fields() {
        return List.of(
                new FormField("registrationNumber", "Registration number", Kind.TEXT),
                new FormField("incorporationDate", "Date of incorporation", Kind.DATE),
                new FormField("beneficialOwners", "Beneficial owners", Kind.TEXT),
                new FormField("authorisedSignatory", "Authorised signatory", Kind.TEXT));
    }

    @Override
    public List<ChecklistItem> checklist() {
        return List.of(
                new ChecklistItem("REGISTRATION", "Company registration verified"),
                new ChecklistItem("BENEFICIAL_OWNERS", "Beneficial owners identified"),
                new ChecklistItem("SIGNATORY", "Signatory is authorised"),
                new ChecklistItem("SANCTIONS", "Company and owners are not on a sanctions list"));
    }
}
