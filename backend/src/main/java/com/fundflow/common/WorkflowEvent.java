package com.fundflow.common;

import java.util.UUID;

/**
 * Something happened in a workflow. Services publish it; the timeline and the e-mail outbox each
 * listen for it (Observer), so the services know about neither.
 *
 * <p>Listeners run synchronously in the publisher's transaction: if one fails, everything rolls back.
 */
public record WorkflowEvent(
        Subject subject, UUID subjectId, String action, UUID actorId, String note, Notice notice) {

    public enum Subject {
        INVESTOR,
        SUBSCRIPTION
    }

    /** An e-mail to send because of this event. */
    public record Notice(UUID recipientId, String title, String text) {
    }
}
