package com.fundflow.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fundflow.security.CurrentUser;
import com.fundflow.security.Role;
import com.fundflow.subscription.dto.SubmitRequest;
import com.fundflow.support.Api;
import com.fundflow.support.IntegrationTest;
import com.fundflow.support.Race;
import com.fundflow.support.TestData;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Revised offers must be reviewed again before any money is committed. */
@IntegrationTest
class SubscriptionWorkflowTest {
    private static final String ROOT = "/subscriptions";
    private static final String BATCH = ROOT + "/batch-accept";
    private static final String REVIEW = "{\"version\":%d,\"reason\":\"Check amount\"}";
    private static final String EDIT = "{\"version\":%d,\"amount\":%s}";
    @Autowired TestData data;
    @Autowired Api api;
    @Autowired SubscriptionService service;
    @Autowired JdbcClient db;
    CurrentUser owner;
    CurrentUser compliance;
    CurrentUser manager;
    UUID fund;

    @BeforeEach
    void setup() {
        data.clear();
        manager = data.user(Role.FUND_MANAGER);
        compliance = data.user(Role.COMPLIANCE);
        owner = data.approvedInvestor();
        fund = data.openFund(manager, "100");
    }

    @Test
    void wholeDongFromCreationThroughAcceptance() throws Exception {
        String body = """
                {"name":"Saigon","currency":"VND","hardCap":100.00,"minTicket":1}
                """;
        String result = api.post(manager, "/funds", body).andExpect(jsonPath("$.data.currency").value("VND"))
                .andReturn().getResponse().getContentAsString();
        String id = com.jayway.jsonpath.JsonPath.read(result, "$.data.id");
        String base = "/funds/" + id;
        api.post(manager, base + "/open", "").andExpect(status().isOk());
        String offer = "{\"fundId\":\"" + id + "\",\"amount\":100.00}";
        api.postWithKey(owner, ROOT, offer.replace("100.00", "99.99"), "dong").andExpect(status().isBadRequest());
        String sent = api.postWithKey(owner, ROOT, offer, "dong").andExpect(jsonPath("$.data.subscription.currency").value("VND"))
                .andReturn().getResponse().getContentAsString();
        String subscriptionId = com.jayway.jsonpath.JsonPath.read(sent, "$.data.subscription.id");
        String path = ROOT + "/" + subscriptionId + "/";
        api.post(compliance, path + "request-changes", REVIEW.formatted(0)).andExpect(status().isOk());
        api.post(owner, path + "resubmit", EDIT.formatted(1, "99.99")).andExpect(status().isBadRequest());
        api.post(owner, path + "resubmit", EDIT.formatted(1, "100.00")).andExpect(status().isOk());
        service.approve(UUID.fromString(subscriptionId), 2, compliance);
        api.post(manager, path + "accept", EDIT.formatted(3, "99.99")).andExpect(status().isBadRequest());
        api.post(manager, path + "accept", EDIT.formatted(3, "100.00")).andExpect(status().isOk());
        assertThat(api.get(manager, base + "/subscriptions.csv").andReturn().getResponse().getContentAsString())
                .contains(",ACCEPTED,VND,100.00,100.00,");
    }

    @Test
    void originalRequestIsStillIdempotentAfterEditingAndOldReviewsAreStale() throws Exception {
        var request = new SubmitRequest(fund, BigDecimal.TEN);
        UUID id = service.submit(request, "offer", owner).subscription().id();
        String path = ROOT + "/" + id + "/";
        api.post(manager, path + "request-changes", REVIEW.formatted(0)).andExpect(status().isConflict());
        api.post(compliance, path + "request-changes", REVIEW.formatted(0))
                .andExpect(jsonPath("$.data.reason").value("Check amount"));
        assertThat(db.sql("SELECT body FROM outbox_message ORDER BY id DESC LIMIT 1").query(String.class).single())
                .contains("Check amount");
        api.post(owner, path + "resubmit", EDIT.formatted(1, "0.5")).andExpect(status().isBadRequest());
        api.post(data.user(Role.INVESTOR), path + "resubmit", EDIT.formatted(1, "20")).andExpect(status().isNotFound());
        api.post(owner, path + "resubmit", EDIT.formatted(1, "20")).andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.reason").isEmpty()).andExpect(jsonPath("$.data.version").value(2));
        var retry = service.submit(request, "offer", owner);
        assertThat(retry.alreadyExists()).isTrue();
        assertThat(retry.subscription().id()).isEqualTo(id);
        assertThat(retry.subscription().requestedAmount()).isEqualByComparingTo("20");
        api.postWithKey(owner, ROOT, "{\"fundId\":\"" + fund + "\",\"amount\":20}", "offer")
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        for (String action : List.of("approve", "reject", "request-changes")) {
            api.post(compliance, path + action, REVIEW.formatted(0)).andExpect(jsonPath("$.code").value("CONCURRENT_CHANGE"));
            api.post(compliance, path + action, "{\"reason\":\"No\"}").andExpect(status().isBadRequest());
        }
        api.post(manager, path + "accept", "{\"amount\":10}").andExpect(status().isBadRequest());
        api.post(owner, path + "resubmit", EDIT.formatted(1, "20")).andExpect(jsonPath("$.code").value("CONCURRENT_CHANGE"));
        assertThat(service.timeline(id, owner)).extracting("action").containsExactly("SUBMITTED", "CHANGES_REQUESTED", "RESUBMITTED");
    }

    @Test
    void onlyOneReviewerCanUseTheSameVersion() throws Exception {
        UUID id = data.submitted(owner, fund, "40");
        var results = Race.run(List.of(() -> service.approve(id, 0, compliance).status().name(),
                () -> service.requestChanges(id, "Edit", 0, compliance).status().name()));
        assertThat(results).containsOnlyOnce("CONCURRENT_CHANGE");
        assertThat(service.get(id, owner).version()).isOne();
        assertThat(service.timeline(id, owner)).hasSize(2);
    }

    @Test
    void staleAcceptanceCannotRaceAnEditOrUseTheNextApproval() throws Exception {
        UUID id = data.readyToAccept(owner, fund, "50");
        service.requestChanges(id, "Edit", 1, manager);
        var results = Race.run(List.of(() -> service.resubmit(id, BigDecimal.TEN, 2, owner).status().name(),
                () -> service.accept(id, BigDecimal.TEN, 1, manager).status().name()));
        assertThat(results).containsExactly("SUBMITTED", "CONCURRENT_CHANGE");
        service.approve(id, 3, compliance);
        api.post(manager, ROOT + "/" + id + "/accept", EDIT.formatted(1, "10"))
                .andExpect(jsonPath("$.code").value("CONCURRENT_CHANGE"));
        assertThat(data.committed(fund)).isZero();
        assertThat(data.ledgerTotal(fund)).isZero();
    }

    @Test
    void remindersDoNotInvalidateTheEditAndEachNewRequestAllowsAnother() throws Exception {
        UUID id = data.readyToAccept(owner, fund, "50");
        String path = ROOT + "/" + id + "/";
        api.post(manager, path + "remind", "").andExpect(status().isConflict());
        api.post(compliance, path + "request-changes", REVIEW.formatted(1)).andExpect(status().isConflict());
        api.post(manager, path + "request-changes", REVIEW.formatted(1)).andExpect(status().isOk());
        api.post(owner, path + "remind", "").andExpect(status().isForbidden());
        api.post(data.user(Role.FUND_MANAGER), path + "remind", "").andExpect(status().isNotFound());
        int before = data.count("outbox_message");
        var results = Race.run(List.of(() -> service.remind(id, manager).status().name(),
                () -> service.remind(id, compliance).status().name()));
        assertThat(results).containsExactlyInAnyOrder("CHANGES_REQUESTED", "INVALID_STATUS");
        assertThat(data.count("outbox_message")).isEqualTo(before + 1);
        assertThat(service.timeline(id, owner).getLast().action()).isEqualTo("REMINDED");
        api.post(manager, path + "remind", "").andExpect(jsonPath("$.msg").value("A reminder was already sent today"));
        db.sql("UPDATE subscription SET reminded_at = now() - interval '24 hours'").update();
        api.post(manager, path + "remind", "").andExpect(jsonPath("$.data.version").value(2));
        service.resubmit(id, BigDecimal.TEN, 2, owner);
        service.requestChanges(id, "Edit again", 3, compliance);
        api.post(compliance, path + "remind", "").andExpect(status().isOk());
        api.post(manager, "/funds/" + fund + "/close", "").andExpect(status().isOk());
        api.post(owner, path + "resubmit", EDIT.formatted(4, "10")).andExpect(jsonPath("$.code").value("FUND_NOT_OPEN"));
        api.post(owner, path + "cancel", "").andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    @Test
    void nobodyIsAskedToChangeAnOfferToAClosedFund() throws Exception {
        UUID waiting = data.submitted(owner, fund, "40");
        UUID toBeChanged = data.submitted(owner, fund, "30");
        service.requestChanges(toBeChanged, "Edit", 0, compliance);
        api.post(manager, "/funds/" + fund + "/close", "").andExpect(status().isOk());
        int emails = data.count("outbox_message");

        api.post(compliance, ROOT + "/" + waiting + "/request-changes", REVIEW.formatted(0))
                .andExpect(jsonPath("$.code").value("FUND_NOT_OPEN"));
        api.post(compliance, ROOT + "/" + toBeChanged + "/remind", "").andExpect(jsonPath("$.code").value("FUND_NOT_OPEN"));

        assertThat(data.count("outbox_message")).isEqualTo(emails);
        api.post(compliance, ROOT + "/" + waiting + "/reject", REVIEW.formatted(0)).andExpect(status().isOk());
    }

    private String batch(UUID... ids) {
        return Stream.of(ids).map(id -> "{\"id\":\"" + id + "\",\"version\":1}")
                .collect(Collectors.joining(",", "{\"items\":[", "]}"));
    }

    @Test
    void batchValidatesBeforeWritingAndContinuesAfterRefusals() throws Exception {
        UUID a = data.readyToAccept(owner, fund, "80");
        UUID b = data.readyToAccept(owner, fund, "30");
        UUID c = data.readyToAccept(owner, fund, "20");
        api.post(compliance, BATCH, batch(a)).andExpect(status().isForbidden());
        for (String body : List.of(batch(), batch(a, a), batch(Stream.generate(UUID::randomUUID).limit(51).toArray(UUID[]::new)))) {
            api.post(manager, BATCH, body).andExpect(status().isBadRequest());
        }
        assertThat(data.committed(fund)).isZero();
        api.post(manager, BATCH, batch(a, b, UUID.randomUUID(), c)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].outcome").value(org.hamcrest.Matchers.contains(
                        "ACCEPTED", "CAPACITY_EXCEEDED", "NOT_FOUND", "ACCEPTED")));
        assertThat(data.committed(fund)).isEqualByComparingTo("100");
        assertThat(data.ledgerTotal(fund)).isEqualByComparingTo("100");
    }

    @Test
    void overlappingBatchesCommitTheSharedItemOnlyOnce() throws Exception {
        UUID a = data.readyToAccept(owner, fund, "60");
        UUID b = data.readyToAccept(owner, fund, "40");
        UUID c = data.readyToAccept(owner, fund, "60");
        Race.run(List.of(
                () -> api.post(manager, BATCH, batch(a, b)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                () -> api.post(manager, BATCH, batch(c, b)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()));
        assertThat(data.committed(fund)).isEqualByComparingTo("100");
        assertThat(data.ledgerTotal(fund)).isEqualByComparingTo("100");
        assertThat(data.count("ledger_entry")).isEqualTo(2);
    }

    @Test
    void fundFilterAndQuotedCsvRespectOwnership() throws Exception {
        CurrentUser stranger = data.user(Role.FUND_MANAGER);
        UUID other = data.openFund(stranger, "100");
        data.submitted(owner, other, "10");
        String path = "/funds/" + fund + "/subscriptions.csv";
        for (String prefix : List.of("=", "+", "-", "@", "\t", "\r")) {
            service.reject(data.submitted(owner, fund, "10"), prefix + "a,\"b\"", 0, compliance);
        }
        for (CurrentUser user : List.of(owner, manager, compliance)) {
            api.get(user, ROOT + "?fundId=" + fund).andExpect(jsonPath("$.data.length()").value(6));
        }
        api.get(stranger, ROOT + "?fundId=" + fund).andExpect(jsonPath("$.data.length()").value(0));
        api.get(stranger, path).andExpect(status().isNotFound());
        api.get(compliance, path).andExpect(status().isForbidden());
        String csv = api.get(manager, path).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")))
                .andReturn().getResponse().getContentAsString();
        assertThat(csv).startsWith("Investor,Status,Currency,Requested,Accepted,Sent,Reason\r\n").doesNotContain("SUBMITTED");
        for (String prefix : List.of("=", "+", "-", "@", "\t", "\r")) {
            assertThat(csv).contains("\"'" + prefix + "a,\"\"b\"\"\"");
        }
    }
}
