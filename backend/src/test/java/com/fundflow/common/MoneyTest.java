package com.fundflow.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {
    @Test
    void displaysTheFundCurrency() {
        BigDecimal amount = new BigDecimal("20000000.00");
        assertThat(Money.format(amount, Currency.USD)).isEqualTo("$20,000,000");
        assertThat(Money.format(amount, Currency.EUR)).isEqualTo("€20,000,000");
        assertThat(Money.format(amount, Currency.GBP)).isEqualTo("£20,000,000");
        assertThat(Money.format(amount, Currency.SGD)).isEqualTo("SGD 20,000,000");
        assertThat(Money.format(amount, Currency.VND)).isEqualTo("₫20,000,000");
        assertThat(Money.format(new BigDecimal("1.25"), Currency.EUR)).isEqualTo("€1.25");
    }
}
