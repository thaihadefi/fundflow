package com.fundflow.common;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Amounts are US dollars in this application. */
public final class Money {

    private Money() {
    }

    /** 20000000.00 becomes $20,000,000. For messages to people only. */
    public static String format(BigDecimal amount) {
        // A new instance each time: DecimalFormat is not thread-safe.
        return new DecimalFormat("$#,##0.##", DecimalFormatSymbols.getInstance(Locale.US)).format(amount);
    }
}
