package com.fundflow.common;

/** The currencies a fund can use. A fund has exactly one, so amounts are never converted. */
public enum Currency {
    USD("$"), EUR("€"), GBP("£"), SGD("SGD "), VND("₫");

    final String prefix;
    final int decimals;

    Currency(String prefix) {
        this.prefix = prefix;
        this.decimals = java.util.Currency.getInstance(name()).getDefaultFractionDigits();
    }
}
