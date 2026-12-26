package com.fundflow.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundflow.support.IntegrationTest;
import com.fundflow.support.Race;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The bug this project avoids, kept as evidence. Reading, checking in Java and then writing is wrong
 * even inside a transaction: both transactions read 0 before either one writes.
 */
@IntegrationTest
class NaiveCommitTest {

    @Autowired JdbcClient db;
    @Autowired PlatformTransactionManager transactionManager;

    @BeforeEach
    void createFundWithoutDatabaseCheck() {
        db.sql("CREATE TABLE naive_fund (hard_cap NUMERIC NOT NULL, committed NUMERIC NOT NULL)").update();
        db.sql("INSERT INTO naive_fund VALUES (100, 0)").update();
    }

    @AfterEach
    void dropTable() {
        db.sql("DROP TABLE naive_fund").update();
    }

    @Test
    void readThenCheckThenWriteOversellsTheFund() throws Exception {
        BigDecimal amount = new BigDecimal("80");
        CyclicBarrier bothHaveRead = new CyclicBarrier(2);
        Callable<String> naiveAccept = () -> new TransactionTemplate(transactionManager).execute(status -> {
            BigDecimal committed = db.sql("SELECT committed FROM naive_fund").query(BigDecimal.class).single();
            await(bothHaveRead);
            if (committed.add(amount).compareTo(new BigDecimal("100")) > 0) {
                return "REFUSED";
            }
            db.sql("UPDATE naive_fund SET committed = committed + ?").param(amount).update();
            return "ACCEPTED";
        });

        assertThat(Race.run(Collections.nCopies(2, naiveAccept))).containsExactly("ACCEPTED", "ACCEPTED");
        assertThat(db.sql("SELECT committed FROM naive_fund").query(BigDecimal.class).single())
                .isEqualByComparingTo("160"); // in a fund of 100
    }

    private static void await(CyclicBarrier barrier) {
        try {
            barrier.await();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
