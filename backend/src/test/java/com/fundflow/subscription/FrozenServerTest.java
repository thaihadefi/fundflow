package com.fundflow.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundflow.security.Role;
import com.fundflow.subscription.dto.SubscriptionResponse;
import com.fundflow.support.IntegrationTest;
import com.fundflow.support.TestData;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class FrozenServerTest {

    @Autowired SubscriptionService service;
    @Autowired TestData data;
    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;

    @Test
    @Timeout(20)
    void acceptanceWaitsForFrozenTransactionToRollBack() throws Exception {
        data.clear();
        var manager = data.user(Role.FUND_MANAGER);
        var fund = data.openFund(manager, "100");
        var id = data.readyToAccept(data.approvedInvestor(), fund, "80");

        CompletableFuture<SubscriptionResponse> acceptance = null;
        try (var frozen = dataSource.getConnection(); var sql = frozen.createStatement()) {
            try (var result = sql.executeQuery("SHOW idle_in_transaction_session_timeout")) {
                result.next();
                assertThat(result.getString(1)).isEqualTo("45s");
            }
            frozen.setAutoCommit(false);
            int pid;
            try (var update = frozen.prepareStatement("""
                    UPDATE fund SET committed_amount = committed_amount + 30
                    WHERE id = ? RETURNING pg_backend_pid()
                    """)) {
                update.setObject(1, fund);
                try (var result = update.executeQuery()) {
                    result.next();
                    pid = result.getInt(1);
                }
            }

            acceptance = CompletableFuture.supplyAsync(() -> service.accept(id, new BigDecimal("80"), 1, manager));
            // Start the short idle timer only after PostgreSQL confirms the lock wait.
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            boolean blocked = false;
            while (!acceptance.isDone() && System.nanoTime() < deadline) {
                if (jdbc.queryForObject("""
                        SELECT EXISTS (SELECT FROM pg_stat_activity
                        WHERE ? = ANY(pg_blocking_pids(pid)))
                        """, Boolean.class, pid)) {
                    blocked = true;
                    break;
                }
                Thread.sleep(10);
            }
            assertThat(blocked).isTrue();
            sql.execute("SET LOCAL idle_in_transaction_session_timeout = '1s'");
            assertThat(acceptance.get(5, TimeUnit.SECONDS).status()).isEqualTo(SubscriptionStatus.ACCEPTED);
            assertThat(data.committed(fund)).isEqualByComparingTo("80");
            assertThat(data.ledgerTotal(fund)).isEqualByComparingTo(data.committed(fund));

            // Let Hikari detect and discard the terminated session.
            try {
                frozen.rollback();
            } catch (SQLException e) {
                String state = e.getSQLState();
                if (!"25P03".equals(state) && (state == null || !state.startsWith("08"))) throw e;
            }
        } catch (Exception | AssertionError failure) {
            // Closing the connection above releases the lock before we wait for the worker.
            if (acceptance != null) {
                try {
                    acceptance.get(5, TimeUnit.SECONDS);
                } catch (Exception cleanup) {
                    failure.addSuppressed(cleanup);
                }
            }
            throw failure;
        }
    }
}
