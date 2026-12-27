package com.fundflow.common;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Checks and displays amounts in the fund's currency. */
public final class Money {

    private Money() {
    }

    /** Refuses an amount that cannot exist in this currency, such as half a dong. 100.00 is fine. */
    public static void validate(BigDecimal amount, Currency currency) {
        if (amount.stripTrailingZeros().scale() > currency.decimals) {
            String rule = currency.decimals == 0 ? "no decimals" : "at most " + currency.decimals + " decimal places";
            throw new BusinessException(ErrorCode.INVALID_REQUEST, currency + " amounts have " + rule);
        }
    }

    /** 20000000.00 becomes $20,000,000. For messages to people only. */
    public static String format(BigDecimal amount, Currency currency) {
        // A new instance each time: DecimalFormat is not thread-safe.
        DecimalFormat format = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US));
        format.setMaximumFractionDigits(currency.decimals);
        return currency.prefix + format.format(amount);
    }
}
