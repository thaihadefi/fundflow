package com.fundflow.investor;

/** One question on the KYC form. The client draws the form from these. */
public record FormField(String key, String label, Kind kind) {

    public enum Kind {
        TEXT,
        DATE
    }
}
