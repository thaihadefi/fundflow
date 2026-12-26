package com.fundflow.subscription;

public enum SubscriptionStatus {
    SUBMITTED,
    COMPLIANCE_APPROVED,
    ACCEPTED,
    REJECTED,
    CANCELLED,
    VOIDED;

    /** The whole state machine. A plain table is enough: the states differ in what may follow, not in behaviour. */
    public boolean canBecome(SubscriptionStatus next) {
        return switch (this) {
            case SUBMITTED -> next == COMPLIANCE_APPROVED || next == REJECTED || next == CANCELLED;
            case COMPLIANCE_APPROVED -> next == ACCEPTED || next == REJECTED || next == CANCELLED;
            case ACCEPTED -> next == VOIDED;
            case REJECTED, CANCELLED, VOIDED -> false;
        };
    }
}
