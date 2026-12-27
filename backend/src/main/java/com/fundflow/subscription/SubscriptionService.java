package com.fundflow.subscription;

import com.fundflow.activity.ActivityResponse;
import com.fundflow.activity.ActivityService;
import com.fundflow.common.BusinessException;
import com.fundflow.common.ErrorCode;
import com.fundflow.common.Money;
import com.fundflow.common.WorkflowEvent;
import com.fundflow.common.WorkflowEvent.Notice;
import com.fundflow.common.WorkflowEvent.Subject;
import com.fundflow.fund.Fund;
import com.fundflow.fund.FundService;
import com.fundflow.investor.Investor;
import com.fundflow.investor.InvestorService;
import com.fundflow.ledger.LedgerService;
import com.fundflow.security.CurrentUser;
import com.fundflow.security.Role;
import com.fundflow.subscription.dto.SubmitRequest;
import com.fundflow.subscription.dto.SubmitResult;
import com.fundflow.subscription.dto.SubscriptionResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The subscription workflow:
 *
 * <pre>
 * investor submits -> Compliance approves -> Fund Manager accepts (uses capacity)
 * </pre>
 *
 * <p>Each public method is one transaction, and each one changes the subscription row before the
 * fund row, so two requests can never wait for each other in a circle.
 */
@Service
@Transactional(readOnly = true)
public class SubscriptionService {

    private final SubscriptionRepository subscriptions;
    private final FundService fundService;
    private final InvestorService investorService;
    private final LedgerService ledgerService;
    private final ActivityService activityService;
    private final ApplicationEventPublisher events;

    public SubscriptionService(SubscriptionRepository subscriptions, FundService fundService,
            InvestorService investorService, LedgerService ledgerService, ActivityService activityService,
            ApplicationEventPublisher events) {
        this.subscriptions = subscriptions;
        this.fundService = fundService;
        this.investorService = investorService;
        this.ledgerService = ledgerService;
        this.activityService = activityService;
        this.events = events;
    }

    /** An offer uses no capacity, so a fund may receive more requests than it can accept. */
    @Transactional
    public SubmitResult submit(SubmitRequest request, String idempotencyKey, CurrentUser user) {
        // 1. Who is asking, and for which fund?
        Investor investor = investorService.requireApproved(user.id());
        Fund fund = fundService.requireVisible(request.fundId(), user);

        // 2. Save the offer. If the key was used before, this is a retry: return the first result.
        UUID id = UUID.randomUUID();
        if (subscriptions.insertIfNew(id, fund.getId(), investor.getId(), request.amount(), idempotencyKey) == 0) {
            return originalOf(request, idempotencyKey, investor);
        }

        // 3. Check the fund's rules. This comes after the insert, so a retry still gets its
        // original answer after the fund closes. Throwing here rolls the insert back and leaves the key free.
        // We may miss a concurrent close. The offer uses no capacity and cannot be accepted once closed.
        checkOffer(fund, request.amount());

        // 4. Record it in the timeline.
        publish(id, "SUBMITTED", user, null, null);
        return new SubmitResult(subscriptions.findResponse(id), false);
    }

    private void checkOffer(Fund fund, BigDecimal amount) {
        FundService.requireOpen(fund);
        Money.validate(amount, fund.getCurrency());
        if (amount.compareTo(fund.getMinTicket()) < 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "The minimum for this fund is " + Money.format(fund.getMinTicket(), fund.getCurrency()));
        }
    }

    /** Compare the original fund and amount, then return the same offer in its current state. */
    private SubmitResult originalOf(SubmitRequest request, String idempotencyKey, Investor investor) {
        Subscription original = subscriptions.findByInvestorIdAndIdempotencyKey(investor.getId(), idempotencyKey);
        boolean sameRequest = original.getFundId().equals(request.fundId())
                && original.getOriginalAmount().compareTo(request.amount()) == 0;
        if (!sameRequest) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                    "This Idempotency-Key was already used for a different request");
        }
        return new SubmitResult(subscriptions.findResponse(original.getId()), true);
    }

    @Transactional
    public SubscriptionResponse approve(UUID id, long version, CurrentUser compliance) {
        Subscription subscription = requireVersion(id, compliance, version);
        changeStatus(subscription, SubscriptionStatus.COMPLIANCE_APPROVED, null, null);
        return finish(subscription, "COMPLIANCE_APPROVED", compliance, null,
                "Compliance approved your subscription", "It is now waiting for the fund manager.");
    }

    /** Accepts all or part of the offer. This is the only place where capacity is used. */
    @Transactional
    public SubscriptionResponse accept(UUID id, BigDecimal amount, long version, CurrentUser manager) {
        Subscription subscription = requireVersion(id, manager, version);
        Fund fund = fundService.require(subscription.getFundId());
        Money.validate(amount, fund.getCurrency());
        if (amount.compareTo(subscription.getRequestedAmount()) > 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Cannot accept more than the investor requested");
        }
        // 1. Mark the subscription as accepted.
        changeStatus(subscription, SubscriptionStatus.ACCEPTED, amount, null);
        // 2. Use the capacity. If there is no room this throws, and step 1 is rolled back with it.
        BigDecimal committed = fundService.commitCapacity(subscription.getFundId(), amount);
        // 3. Write down why the fund's committed amount changed.
        ledgerService.recordCommitment(subscription.getFundId(), id, amount, committed, manager.id());
        // 4. Add to the timeline and queue the e-mail.
        String message = "Accepted amount: " + Money.format(amount, fund.getCurrency());
        return finish(subscription, "ACCEPTED", manager, message, "Your subscription was accepted", message);
    }

    /** Undoes an acceptance made by mistake. The ledger keeps both the commitment and its reversal. */
    @Transactional
    public SubscriptionResponse voidAcceptance(UUID id, String reason, CurrentUser manager) {
        Subscription subscription = requireVisible(id, manager);
        BigDecimal amount = subscription.getAcceptedAmount();
        changeStatus(subscription, SubscriptionStatus.VOIDED, amount, reason);
        BigDecimal committed = fundService.releaseCapacity(subscription.getFundId(), amount);
        ledgerService.recordReversal(subscription.getFundId(), id, amount, committed, manager.id());
        return finish(subscription, "VOIDED", manager, reason,
                "The acceptance of your subscription was voided", "Reason: " + reason);
    }

    /** Each reviewer can only reject at their own step. */
    @Transactional
    public SubscriptionResponse reject(UUID id, String reason, long version, CurrentUser reviewer) {
        return review(id, reason, version, reviewer, SubscriptionStatus.REJECTED);
    }

    /** Like a rejection, but the investor may correct the offer and send it again. */
    @Transactional
    public SubscriptionResponse requestChanges(UUID id, String reason, long version, CurrentUser reviewer) {
        return review(id, reason, version, reviewer, SubscriptionStatus.CHANGES_REQUESTED);
    }

    private SubscriptionResponse review(UUID id, String reason, long version, CurrentUser reviewer, SubscriptionStatus next) {
        Subscription subscription = requireVersion(id, reviewer, version);
        SubscriptionStatus ownStep = reviewer.role() == Role.COMPLIANCE
                ? SubscriptionStatus.SUBMITTED
                : SubscriptionStatus.COMPLIANCE_APPROVED;
        if (subscription.getStatus() != ownStep) {
            throw invalidStatus(subscription, next);
        }
        if (next == SubscriptionStatus.CHANGES_REQUESTED) {
            requireFundOpen(subscription);
        }
        changeStatus(subscription, next, null, reason);
        if (next == SubscriptionStatus.CHANGES_REQUESTED) {
            return finish(subscription, next.name(), reviewer, reason, "Your subscription needs changes", reason);
        }
        return finish(subscription, "REJECTED", reviewer, reason,
                "Your subscription was rejected", "Reason: " + reason);
    }

    /**
     * A closed fund takes no changed offers, so nobody should be asked to change one. We may miss a
     * close at the same moment. That is harmless: resubmit checks again, and the investor can withdraw.
     */
    private void requireFundOpen(Subscription subscription) {
        FundService.requireOpen(fundService.require(subscription.getFundId()));
    }

    /** Goes back to the first step, because Compliance approved a different amount. */
    @Transactional
    public SubscriptionResponse resubmit(UUID id, BigDecimal amount, long version, CurrentUser investor) {
        Subscription subscription = requireVersion(id, investor, version);
        // Lock the offer before checking the fund. A refusal rolls back this edit.
        changeStatus(subscription, SubscriptionStatus.SUBMITTED, null, null, amount);
        checkOffer(fundService.require(subscription.getFundId()), amount);
        publish(id, "RESUBMITTED", investor, null, null);
        return subscriptions.findResponse(id);
    }

    /** The UPDATE decides whether 24 hours have passed, so two reviewers cannot both send one. */
    @Transactional
    public SubscriptionResponse remind(UUID id, CurrentUser reviewer) {
        Subscription subscription = requireVisible(id, reviewer);
        if (subscription.getStatus() != SubscriptionStatus.CHANGES_REQUESTED) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "No changes are pending");
        }
        requireFundOpen(subscription);
        if (subscriptions.remind(id, subscription.getVersion()) == 0) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "A reminder was already sent today");
        }
        return finish(subscription, "REMINDED", reviewer, null, "Subscription reminder",
                "Please update and resubmit your subscription.");
    }

    /** An investor may withdraw an offer until it is accepted. */
    @Transactional
    public SubscriptionResponse cancel(UUID id, CurrentUser investor) {
        Subscription subscription = requireVisible(id, investor);
        changeStatus(subscription, SubscriptionStatus.CANCELLED, null, null);
        publish(id, "CANCELLED", investor, null, null);
        return subscriptions.findResponse(id);
    }

    public List<SubscriptionResponse> list(CurrentUser user, UUID fundId) {
        return switch (user.role()) {
            case INVESTOR -> subscriptions.findByInvestorUser(user.id(), fundId);
            case FUND_MANAGER -> subscriptions.findByFundManager(user.id(), fundId);
            case COMPLIANCE -> subscriptions.findAllResponses(fundId);
        };
    }

    public SubscriptionResponse get(UUID id, CurrentUser user) {
        return subscriptions.findResponse(requireVisible(id, user).getId());
    }

    public List<ActivityResponse> timeline(UUID id, CurrentUser user) {
        return activityService.timeline(Subject.SUBSCRIPTION, requireVisible(id, user).getId());
    }

    /**
     * Two checks: is this step allowed from the status we read, and is that status still true when
     * we write? The second one stops two people from deciding on the same subscription.
     */
    private void changeStatus(Subscription subscription, SubscriptionStatus next, BigDecimal acceptedAmount, String reason) {
        changeStatus(subscription, next, acceptedAmount, reason, subscription.getRequestedAmount());
    }

    private void changeStatus(Subscription subscription, SubscriptionStatus next, BigDecimal acceptedAmount,
            String reason, BigDecimal requested) {
        if (!subscription.getStatus().canBecome(next)) {
            throw invalidStatus(subscription, next);
        }
        if (subscriptions.changeStatus(subscription.getId(), subscription.getStatus(), next, acceptedAmount, reason,
                subscription.getVersion(), requested) == 0) {
            throw new BusinessException(ErrorCode.CONCURRENT_CHANGE, "Someone else just changed this subscription");
        }
    }

    // After an edit the status can be SUBMITTED again, but the reviewer saw a different amount.
    private Subscription requireVersion(UUID id, CurrentUser user, long version) {
        Subscription subscription = requireVisible(id, user);
        if (subscription.getVersion() != version) {
            throw new BusinessException(ErrorCode.CONCURRENT_CHANGE, "The subscription changed. Reload it.");
        }
        return subscription;
    }

    /** Investors see their own, managers see those in their funds, Compliance sees all. */
    private Subscription requireVisible(UUID id, CurrentUser user) {
        return subscriptions.findById(id)
                .filter(subscription -> switch (user.role()) {
                    case INVESTOR -> investorService.require(subscription.getInvestorId()).getUserId().equals(user.id());
                    case FUND_MANAGER -> fundService.require(subscription.getFundId()).getManagerId().equals(user.id());
                    case COMPLIANCE -> true;
                })
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Subscription not found"));
    }

    /** The end of every review step: publish the event, tell the investor, return the new state. */
    private SubscriptionResponse finish(Subscription subscription, String action, CurrentUser actor, String note,
            String title, String text) {
        SubscriptionResponse response = subscriptions.findResponse(subscription.getId());
        UUID investorUserId = investorService.require(subscription.getInvestorId()).getUserId();
        publish(subscription.getId(), action, actor, note,
                new Notice(investorUserId, title, "Fund: " + response.fundName() + "\n" + text));
        return response;
    }

    private void publish(UUID id, String action, CurrentUser actor, String note, Notice notice) {
        events.publishEvent(new WorkflowEvent(Subject.SUBSCRIPTION, id, action, actor.id(), note, notice));
    }

    private static BusinessException invalidStatus(Subscription subscription, SubscriptionStatus next) {
        return new BusinessException(ErrorCode.INVALID_STATUS,
                "A subscription in status " + subscription.getStatus() + " cannot become " + next);
    }
}
