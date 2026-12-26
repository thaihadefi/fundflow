package com.fundflow.subscription;

public enum SubscriptionStatus {
    CHANGES_REQUESTED,
    SUBMITTED,
    COMPLIANCE_APPROVED,
    ACCEPTED,
    REJECTED,
    CANCELLED,
    VOIDED;

    /** The whole state machine. A plain table is enough: the states differ in what may follow, not in behaviour. */
    public boolean canBecome(SubscriptionStatus next) {
        return switch (this) {
            case CHANGES_REQUESTED -> next == SUBMITTED || next == CANCELLED;
            case SUBMITTED -> next == COMPLIANCE_APPROVED || next == CHANGES_REQUESTED || next == REJECTED || next == CANCELLED;
            case COMPLIANCE_APPROVED -> next == ACCEPTED || next == CHANGES_REQUESTED || next == REJECTED || next == CANCELLED;
            case ACCEPTED -> next == VOIDED;
            case REJECTED, CANCELLED, VOIDED -> false;
        };
    }
}
