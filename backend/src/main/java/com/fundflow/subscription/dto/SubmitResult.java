package com.fundflow.subscription.dto;

/** {@code alreadyExists} is true when a retried request found its original subscription. */
public record SubmitResult(SubscriptionResponse subscription, boolean alreadyExists) {
}
