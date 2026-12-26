package com.fundflow.subscription;

import com.fundflow.common.BusinessException;
import com.fundflow.common.ErrorCode;
import com.fundflow.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** A separate bean lets Spring start a transaction per accept. A call inside the same bean skips @Transactional. */
@Service
class BatchAcceptance {
    record Item(@NotNull UUID id, @NotNull Long version) {}
    record Request(@NotNull @Size(min = 1, max = 50) List<@Valid @NotNull Item> items) {}
    record Result(UUID id, String outcome, String message) {}

    private final SubscriptionService subscriptions;

    BatchAcceptance(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    List<Result> accept(List<Item> items, CurrentUser manager) {
        if (items.stream().map(Item::id).distinct().count() != items.size()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Choose each subscription only once");
        }
        List<Result> results = new ArrayList<>();
        for (Item item : items) {
            try {
                var amount = subscriptions.get(item.id(), manager).requestedAmount();
                subscriptions.accept(item.id(), amount, item.version(), manager);
                results.add(new Result(item.id(), "ACCEPTED", "Accepted"));
            } catch (BusinessException e) {
                results.add(new Result(item.id(), e.code().name(), e.getMessage()));
            }
        }
        return results;
    }
}
