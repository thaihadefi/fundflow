package com.fundflow.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundflow.security.CurrentUser;
import com.fundflow.security.Role;
import com.fundflow.support.Api;
import com.fundflow.support.IntegrationTest;
import com.fundflow.support.TestData;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class SubscriptionApiTest {

    @Autowired Api api;
    @Autowired TestData data;
    @Autowired JdbcClient db;

    CurrentUser manager;
    CurrentUser compliance;
    CurrentUser investor;
    UUID fund;

    @BeforeEach
    void setUp() {
        data.clear();
        manager = data.user(Role.FUND_MANAGER);
        compliance = data.user(Role.COMPLIANCE);
        investor = data.approvedInvestor();
        fund = data.openFund(manager, "100");
    }

    private String request(String amount) {
        return "{\"fundId\": \"%s\", \"amount\": %s}".formatted(fund, amount);
    }

    private static String path(UUID id, String action) {
        return "/subscriptions/" + id + "/" + action;
    }

    @Test
    void retryReturnsTheOriginalAndADifferentRequestIsRefused() throws Exception {
        api.postWithKey(investor, "/subscriptions", request("80"), "key-1")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.alreadyExists").value(false));
        api.post(manager, "/funds/" + fund + "/close", "").andExpect(status().isOk());
        api.postWithKey(investor, "/subscriptions", request("80.00"), "key-1")
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.alreadyExists").value(true));
        api.postWithKey(investor, "/subscriptions", request("70"), "key-1")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        assertThat(data.count("subscription")).isEqualTo(1);
    }

    @Test
    void refusedSubmissionLeavesTheKeyFree() throws Exception {
        api.postWithKey(investor, "/subscriptions", request("0.5"), "key-1").andExpect(status().isBadRequest());
        api.postWithKey(investor, "/subscriptions", request("80"), "key-1").andExpect(status().isCreated());
    }

    @Test
    void submittingNeedsAKeyAnApprovedProfileAndAnOpenFund() throws Exception {
        api.post(investor, "/subscriptions", request("80")).andExpect(status().isBadRequest());
        api.postWithKey(data.user(Role.INVESTOR), "/subscriptions", request("80"), "k")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("KYC_NOT_APPROVED"));
        api.post(manager, "/funds/" + fund + "/close", "").andExpect(status().isOk());
        api.postWithKey(investor, "/subscriptions", request("80"), "k")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FUND_NOT_OPEN"));
    }

    @Test
    void onlyAcceptanceUsesCapacityAndItMayBePartial() throws Exception {
        UUID first = data.readyToAccept(investor, fund, "80");
        UUID second = data.readyToAccept(investor, fund, "80");
        assertThat(data.committed(fund)).isEqualByComparingTo("0");

        api.post(manager, path(first, "accept"), "{\"version\": 1, \"amount\": 80}").andExpect(status().isOk());
        api.post(manager, path(second, "accept"), "{\"version\": 1, \"amount\": 80}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CAPACITY_EXCEEDED"))
                .andExpect(jsonPath("$.msg").value("There is not enough room left under the hard cap"));
        api.get(manager, "/subscriptions/" + second).andExpect(jsonPath("$.data.status").value("COMPLIANCE_APPROVED"));
        api.post(manager, path(second, "accept"), "{\"version\": 1, \"amount\": 81}").andExpect(status().isBadRequest());
        api.post(manager, path(second, "accept"), "{\"version\": 1, \"amount\": 20}")
                .andExpect(jsonPath("$.data.acceptedAmount").value(20)).andExpect(jsonPath("$.data.requestedAmount").value(80));
        assertThat(data.committed(fund)).isEqualByComparingTo("100");
    }

    @Test
    void voidingAddsAReversalAndKeepsHistory() throws Exception {
        UUID id = data.readyToAccept(investor, fund, "80");
        api.post(manager, path(id, "accept"), "{\"version\": 1, \"amount\": 60}").andExpect(status().isOk());
        api.post(manager, path(id, "void"), "{\"reason\": \"Wrong investor\"}")
                .andExpect(jsonPath("$.data.status").value("VOIDED"));
        api.post(manager, path(id, "void"), "{\"reason\": \"Again\"}").andExpect(status().isConflict());

        api.get(compliance, "/funds/" + fund + "/ledger")
                .andExpect(jsonPath("$.data[*].type").value(contains("COMMITMENT", "REVERSAL")))
                .andExpect(jsonPath("$.data[*].amount").value(contains(60.0, -60.0)))
                .andExpect(jsonPath("$.data[*].committedAfter").value(contains(60.0, 0.0)));
        api.get(manager, "/funds/" + fund + "/reconciliation").andExpect(jsonPath("$.data.matches").value(true));
        api.get(investor, path(id, "activity"))
                .andExpect(jsonPath("$.data[*].action").value(contains("SUBMITTED", "COMPLIANCE_APPROVED", "ACCEPTED", "VOIDED")));
    }

    @Test
    void commitmentsAreFinalOnceTheFundCloses() throws Exception {
        UUID id = data.readyToAccept(investor, fund, "80");
        UUID late = data.readyToAccept(investor, fund, "10");
        api.post(manager, path(id, "accept"), "{\"version\": 1, \"amount\": 80}").andExpect(status().isOk());
        api.post(manager, "/funds/" + fund + "/close", "").andExpect(status().isOk());
        api.post(manager, path(id, "void"), "{\"reason\": \"Late\"}").andExpect(jsonPath("$.code").value("FUND_NOT_OPEN"));
        api.post(manager, path(late, "accept"), "{\"version\": 1, \"amount\": 10}").andExpect(jsonPath("$.code").value("FUND_NOT_OPEN"));
        assertThat(data.committed(fund)).isEqualByComparingTo("80");
        assertThat(data.ledgerTotal(fund)).isEqualByComparingTo("80");
    }

    @Test
    void ledgerCannotBeRewritten() throws Exception {
        UUID id = data.readyToAccept(investor, fund, "80");
        api.post(manager, path(id, "accept"), "{\"version\": 1, \"amount\": 80}").andExpect(status().isOk());
        assertThatThrownBy(() -> db.sql("UPDATE ledger_entry SET amount = 1").update()).hasMessageContaining("append-only");
        assertThatThrownBy(() -> db.sql("DELETE FROM ledger_entry").update()).hasMessageContaining("append-only");
        assertAll(
                () -> assertThatThrownBy(() -> db.sql("TRUNCATE ledger_entry").update())
                        .hasMessageContaining("append-only"),
                () -> assertThatThrownBy(() -> db.sql("TRUNCATE app_user CASCADE").update())
                        .hasMessageContaining("append-only"));
    }

    @Test
    void ifTheLedgerFailsNothingIsAccepted() {
        UUID id = data.readyToAccept(investor, fund, "80");
        db.sql("ALTER TABLE ledger_entry ADD CONSTRAINT always_fails CHECK (amount < 0) NOT VALID").update();
        try {
            api.post(manager, path(id, "accept"), "{\"version\": 1, \"amount\": 80}")
                    .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.msg").value("Something went wrong"));
            assertThat(data.committed(fund)).isEqualByComparingTo("0");
            api.get(manager, "/subscriptions/" + id).andExpect(jsonPath("$.data.status").value("COMPLIANCE_APPROVED"));
        } catch (Exception e) {
            throw new AssertionError(e);
        } finally {
            db.sql("ALTER TABLE ledger_entry DROP CONSTRAINT always_fails").update();
        }
    }

    @Test
    void eachRoleActsOnlyAtItsOwnStep() throws Exception {
        UUID id = data.submitted(investor, fund, "80");
        api.post(manager, path(id, "accept"), "{\"version\": 0, \"amount\": 80}").andExpect(status().isConflict());
        api.post(manager, path(id, "reject"), "{\"version\": 0, \"reason\": \"No\"}").andExpect(status().isConflict());
        api.post(manager, path(id, "approve"), "{\"version\": 0}").andExpect(status().isForbidden());
        api.post(compliance, path(id, "approve"), "{\"version\": 0}").andExpect(status().isOk());
        api.post(compliance, path(id, "reject"), "{\"version\": 1, \"reason\": \"No\"}").andExpect(status().isConflict());
        api.post(compliance, path(id, "accept"), "{\"version\": 1, \"amount\": 80}").andExpect(status().isForbidden());
        api.post(manager, path(id, "reject"), "{\"version\": 1, \"reason\": \"No\"}").andExpect(jsonPath("$.data.status").value("REJECTED"));
    }

    @Test
    void strangersSeeNothing() throws Exception {
        UUID id = data.submitted(investor, fund, "80");
        CurrentUser otherInvestor = data.approvedInvestor();
        CurrentUser otherManager = data.user(Role.FUND_MANAGER);
        api.get(otherInvestor, "/subscriptions/" + id).andExpect(status().isNotFound());
        api.get(otherInvestor, "/subscriptions").andExpect(jsonPath("$.data.length()").value(0));
        api.post(otherInvestor, path(id, "cancel"), "").andExpect(status().isNotFound());
        api.get(otherManager, path(id, "activity")).andExpect(status().isNotFound());
        api.get(otherManager, "/funds/" + fund + "/ledger").andExpect(status().isNotFound());
        api.get(investor, "/funds/" + fund + "/ledger").andExpect(status().isForbidden());
        api.get(investor, "/subscriptions").andExpect(jsonPath("$.data.length()").value(1));
    }
}
