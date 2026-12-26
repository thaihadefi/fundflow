package com.fundflow.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundflow.security.CurrentUser;
import com.fundflow.security.Role;
import com.fundflow.subscription.dto.SubmitRequest;
import com.fundflow.support.IntegrationTest;
import com.fundflow.support.Race;
import com.fundflow.support.TestData;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The promise of the project: whatever happens at the same moment, the cap holds and the ledger agrees. */
@IntegrationTest
class HardCapConcurrencyTest {

    @Autowired SubscriptionService service;
    @Autowired TestData data;

    CurrentUser manager;
    CurrentUser investor;
    UUID fund;

    @BeforeEach
    void setUp() {
        data.clear();
        manager = data.user(Role.FUND_MANAGER);
        investor = data.approvedInvestor();
        fund = data.openFund(manager, "100");
    }

    @AfterEach
    void ledgerExplainsTheCommittedAmount() {
        assertThat(data.ledgerTotal(fund)).isEqualByComparingTo(data.committed(fund));
    }

    private Callable<String> accept(UUID id, String amount) {
        return () -> service.accept(id, new BigDecimal(amount), 1, manager).status().name();
    }

    @RepeatedTest(10)
    void twoLargeAcceptancesCannotBothFit() throws Exception {
        UUID a = data.readyToAccept(investor, fund, "80");
        UUID b = data.readyToAccept(investor, fund, "80");
        assertThat(Race.run(List.of(accept(a, "80"), accept(b, "80"))))
                .containsExactlyInAnyOrder("ACCEPTED", "CAPACITY_EXCEEDED");
        assertThat(data.committed(fund)).isEqualByComparingTo("80");
    }

    @Test
    void fiftySmallAcceptancesFillTheFundExactly() throws Exception {
        List<Callable<String>> tasks = IntStream.range(0, 50)
                .mapToObj(i -> accept(data.readyToAccept(investor, fund, "5"), "5")).toList();
        List<String> results = Race.run(tasks);
        assertThat(Collections.frequency(results, "ACCEPTED")).isEqualTo(20);
        assertThat(Collections.frequency(results, "CAPACITY_EXCEEDED")).isEqualTo(30);
        assertThat(data.committed(fund)).isEqualByComparingTo("100");
    }

    @RepeatedTest(5)
    void sameSubscriptionAcceptedTwiceUsesCapacityOnce() throws Exception {
        UUID id = data.readyToAccept(investor, fund, "30");
        assertThat(Race.run(Collections.nCopies(5, accept(id, "30")))).containsOnlyOnce("ACCEPTED");
        assertThat(data.committed(fund)).isEqualByComparingTo("30");
    }

    @RepeatedTest(5)
    void sameAcceptanceVoidedTwiceReleasesCapacityOnce() throws Exception {
        UUID id = data.readyToAccept(investor, fund, "30");
        UUID other = data.readyToAccept(investor, fund, "50");
        service.accept(id, new BigDecimal("30"), 1, manager);
        service.accept(other, new BigDecimal("50"), 1, manager);
        Callable<String> voidIt = () -> service.voidAcceptance(id, "Mistake", manager).status().name();
        assertThat(Race.run(Collections.nCopies(5, voidIt))).containsOnlyOnce("VOIDED");
        assertThat(data.committed(fund)).isEqualByComparingTo("50");
    }

    @RepeatedTest(10)
    void cancelAndAcceptTogetherGiveOneWinner() throws Exception {
        UUID id = data.readyToAccept(investor, fund, "80");
        List<String> results = Race.run(List.of(
                accept(id, "80"), () -> service.cancel(id, investor).status().name()));
        SubscriptionStatus finalStatus = service.get(id, investor).status();
        assertThat(finalStatus).isIn(SubscriptionStatus.ACCEPTED, SubscriptionStatus.CANCELLED);
        assertThat(results).containsOnlyOnce(finalStatus.name())
                .containsAnyOf("INVALID_STATUS", "CONCURRENT_CHANGE");
        assertThat(data.committed(fund))
                .isEqualByComparingTo(finalStatus == SubscriptionStatus.ACCEPTED ? "80" : "0");
    }

    @RepeatedTest(5)
    void sameKeySentTenTimesCreatesOneSubscription() throws Exception {
        SubmitRequest request = new SubmitRequest(fund, new BigDecimal("80"));
        List<String> results = Race.run(Collections.nCopies(10,
                () -> service.submit(request, "same-key", investor).alreadyExists() ? "EXISTING" : "CREATED"));
        assertThat(results).containsOnlyOnce("CREATED").containsOnly("CREATED", "EXISTING");
        assertThat(data.count("subscription")).isEqualTo(1);
    }
}
