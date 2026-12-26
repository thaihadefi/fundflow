package com.fundflow.investor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundflow.investor.dto.InvestorResponse;
import com.fundflow.investor.dto.ReviewRequests;
import com.fundflow.security.CurrentUser;
import com.fundflow.security.Role;
import com.fundflow.support.Api;
import com.fundflow.support.IntegrationTest;
import com.fundflow.support.Race;
import com.fundflow.support.TestData;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;

@IntegrationTest
class InvestorApiTest {

    private static final String INDIVIDUAL = """
            {"legalName": "An Nguyen", "country": "VN", "investorType": "INDIVIDUAL",
             "details": {"dateOfBirth": "1990-01-31", "occupation": "Engineer", "sourceOfFunds": "Salary"}}""";
    private static final String INSTITUTION = """
            {"legalName": "Lotus Capital", "country": "SG", "investorType": "INSTITUTION",
             "details": {"registrationNumber": "SG-1", "incorporationDate": "2010-05-01",
                         "beneficialOwners": "An Nguyen", "authorisedSignatory": "Binh Tran"}}""";

    @Autowired Api api;
    @Autowired TestData data;
    @Autowired InvestorService investorService;

    CurrentUser investor;
    CurrentUser compliance;

    @BeforeEach
    void setUp() {
        data.clear();
        investor = data.user(Role.INVESTOR);
        compliance = data.user(Role.COMPLIANCE);
    }

    private UUID submit(String json) throws Exception {
        String body = api.put(investor, "/investors/me", json).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.data.id"));
    }

    private long version(UUID id) {
        return investorService.getForReview(id).version();
    }

    @Test
    void formAndChecklistDependOnTypeAndCountry() throws Exception {
        api.get(investor, "/investors/form?type=INDIVIDUAL").andExpect(jsonPath("$.data[0].key").value("dateOfBirth"));
        api.get(investor, "/investors/form?type=INSTITUTION").andExpect(jsonPath("$.data.length()").value(4));

        UUID id = submit(INDIVIDUAL.replace("\"VN\"", "\"IR\""));
        assertThat(investorService.getForReview(id).checklist()).extracting(ChecklistItem::code)
                .containsExactly("IDENTITY", "SANCTIONS", "SOURCE_OF_FUNDS", "ENHANCED_DUE_DILIGENCE");
    }

    @Test
    void answersMustMatchTheType() throws Exception {
        api.put(investor, "/investors/me", INDIVIDUAL.replace("INDIVIDUAL", "INSTITUTION")).andExpect(status().isBadRequest());
        api.put(investor, "/investors/me", INDIVIDUAL.replace("1990-01-31", "2990-01-31")).andExpect(status().isBadRequest());
        api.put(investor, "/investors/me", INDIVIDUAL.replace("1990-01-31", "yesterday")).andExpect(status().isBadRequest());
        api.put(investor, "/investors/me", INDIVIDUAL.replace("\"VN\"", "\"ZZ\"")).andExpect(status().isBadRequest());
        api.put(investor, "/investors/me", INDIVIDUAL.replace("\"Salary\"", "null")).andExpect(status().isBadRequest());
        api.put(investor, "/investors/me", INDIVIDUAL.replace("\"occupation\"", "\"extra\": \"x\", \"occupation\""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changesAreRequestedFixedAndApproved() throws Exception {
        UUID id = submit(INSTITUTION);
        api.put(investor, "/investors/me", INSTITUTION).andExpect(status().isConflict()); // locked while in review

        api.post(compliance, "/investors/" + id + "/request-changes", """
                {"version": %d, "comments": [{"field": "beneficialOwners", "message": "List everyone above 25%%"}]}"""
                .formatted(version(id))).andExpect(status().isOk());
        api.get(investor, "/investors/me")
                .andExpect(jsonPath("$.data.kycStatus").value("CHANGES_REQUESTED"))
                .andExpect(jsonPath("$.data.openComments[0].field").value("beneficialOwners"))
                .andExpect(jsonPath("$.data.checklist.length()").value(0));

        api.put(investor, "/investors/me", INSTITUTION.replace("An Nguyen", "An Nguyen, Chi Le"))
                .andExpect(jsonPath("$.data.kycStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.openComments.length()").value(0));

        api.post(compliance, "/investors/" + id + "/approve",
                "{\"version\": %d, \"confirmedChecklist\": [\"SANCTIONS\"]}".formatted(version(id)))
                .andExpect(status().isBadRequest());
        api.post(compliance, "/investors/" + id + "/approve", """
                {"version": %d, "confirmedChecklist": ["REGISTRATION", "BENEFICIAL_OWNERS", "SIGNATORY", "SANCTIONS"]}"""
                .formatted(version(id))).andExpect(jsonPath("$.data.kycStatus").value("APPROVED"));

        api.get(investor, "/investors/" + id + "/activity")
                .andExpect(jsonPath("$.data[*].action").value(
                        org.hamcrest.Matchers.contains("SUBMITTED", "CHANGES_REQUESTED", "RESUBMITTED", "APPROVED")));
    }

    @Test
    void reviewerCannotDecideOnAnOldVersion() throws Exception {
        UUID id = submit(INDIVIDUAL);
        long seen = version(id);
        api.post(compliance, "/investors/" + id + "/request-changes", """
                {"version": %d, "comments": [{"field": "occupation", "message": "More detail"}]}""".formatted(seen))
                .andExpect(status().isOk());
        submit(INDIVIDUAL.replace("Engineer", "Politician"));
        api.post(compliance, "/investors/" + id + "/approve", """
                {"version": %d, "confirmedChecklist": ["IDENTITY", "SANCTIONS", "SOURCE_OF_FUNDS"]}""".formatted(seen))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_CHANGE"));
    }

    @Test
    void twoReviewersAtOnceGiveOneDecision() throws Exception {
        UUID id = submit(INDIVIDUAL);
        long seen = version(id);
        List<String> results = Race.run(List.of(
                () -> decide(() -> investorService.approve(id,
                        new ReviewRequests.Approve(seen, Set.of("IDENTITY", "SANCTIONS", "SOURCE_OF_FUNDS")), compliance)),
                () -> decide(() -> investorService.reject(id, new ReviewRequests.Reject(seen, "No"), compliance))));
        assertThat(results).containsOnlyOnce("OK");
        assertThat(investorService.timeline(id, compliance)).hasSize(2); // submitted + one decision
    }

    private static String decide(java.util.function.Supplier<InvestorResponse> decision) {
        try {
            decision.get();
            return "OK";
        } catch (OptimisticLockingFailureException e) {
            return "STALE";
        }
    }

    @Test
    void investorsCannotReviewOrReadOthers() throws Exception {
        UUID id = submit(INDIVIDUAL);
        CurrentUser stranger = data.user(Role.INVESTOR);
        api.get(stranger, "/investors/" + id + "/activity").andExpect(status().isNotFound());
        api.get(investor, "/investors/" + id).andExpect(status().isForbidden());
        api.post(investor, "/investors/" + id + "/approve", "{\"version\": 0, \"confirmedChecklist\": []}")
                .andExpect(status().isForbidden());
    }
}
