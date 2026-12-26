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
 * The subscription workflow. Each public method is one transaction, and each one changes the
 * subscription row before the fund row, so two requests can never wait for each other in a circle.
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
        Investor investor = investorService.requireApproved(user.id());
        Fund fund = fundService.requireVisible(request.fundId(), user);

        UUID id = UUID.randomUUID();
        if (subscriptions.insertIfNew(id, fund.getId(), investor.getId(), request.amount(), idempotencyKey) == 0) {
            return originalOf(request, idempotencyKey, investor);
        }

        // Checked after the insert, so a retry still gets its original answer after the fund closes.
        // Throwing here rolls the insert back and leaves the key free.
        FundService.requireOpen(fund);
        if (request.amount().compareTo(fund.getMinTicket()) < 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "The minimum for this fund is " + Money.format(fund.getMinTicket()));
        }
        publish(id, "SUBMITTED", user, null, null);
        return new SubmitResult(subscriptions.findResponse(id), false);
    }

    private SubmitResult originalOf(SubmitRequest request, String idempotencyKey, Investor investor) {
        Subscription original = subscriptions.findByInvestorIdAndIdempotencyKey(investor.getId(), idempotencyKey);
        boolean sameRequest = original.getFundId().equals(request.fundId())
                && original.getRequestedAmount().compareTo(request.amount()) == 0;
        if (!sameRequest) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                    "This Idempotency-Key was already used for a different request");
        }
        return new SubmitResult(subscriptions.findResponse(original.getId()), true);
    }

    @Transactional
    public SubscriptionResponse approve(UUID id, CurrentUser compliance) {
        Subscription subscription = requireVisible(id, compliance);
        changeStatus(subscription, SubscriptionStatus.COMPLIANCE_APPROVED, null, null);
        return finish(subscription, "COMPLIANCE_APPROVED", compliance, null,
                "Compliance approved your subscription", "It is now waiting for the fund manager.");
    }

    /** Accepts all or part of the offer. This is the only place where capacity is used. */
    @Transactional
    public SubscriptionResponse accept(UUID id, BigDecimal amount, CurrentUser manager) {
        Subscription subscription = requireVisible(id, manager);
        if (amount.compareTo(subscription.getRequestedAmount()) > 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Cannot accept more than the investor requested");
        }
        changeStatus(subscription, SubscriptionStatus.ACCEPTED, amount, null);
        // If there is no room this throws, and the status change above is rolled back with it.
        BigDecimal committed = fundService.commitCapacity(subscription.getFundId(), amount);
        ledgerService.recordCommitment(subscription.getFundId(), id, amount, committed, manager.id());
        return finish(subscription, "ACCEPTED", manager, "Accepted amount: " + Money.format(amount),
                "Your subscription was accepted", "Accepted amount: " + Money.format(amount));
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
    public SubscriptionResponse reject(UUID id, String reason, CurrentUser reviewer) {
        Subscription subscription = requireVisible(id, reviewer);
        SubscriptionStatus ownStep = reviewer.role() == Role.COMPLIANCE
                ? SubscriptionStatus.SUBMITTED
                : SubscriptionStatus.COMPLIANCE_APPROVED;
        if (subscription.getStatus() != ownStep) {
            throw invalidStatus(subscription, SubscriptionStatus.REJECTED);
        }
        changeStatus(subscription, SubscriptionStatus.REJECTED, null, reason);
        return finish(subscription, "REJECTED", reviewer, reason,
                "Your subscription was rejected", "Reason: " + reason);
    }

    @Transactional
    public SubscriptionResponse cancel(UUID id, CurrentUser investor) {
        Subscription subscription = requireVisible(id, investor);
        changeStatus(subscription, SubscriptionStatus.CANCELLED, null, null);
        publish(id, "CANCELLED", investor, null, null);
        return subscriptions.findResponse(id);
    }

    public List<SubscriptionResponse> list(CurrentUser user) {
        return switch (user.role()) {
            case INVESTOR -> subscriptions.findByInvestorUser(user.id());
            case FUND_MANAGER -> subscriptions.findByFundManager(user.id());
            case COMPLIANCE -> subscriptions.findAllResponses();
        };
    }

    public SubscriptionResponse get(UUID id, CurrentUser user) {
        return subscriptions.findResponse(requireVisible(id, user).getId());
    }

    public List<ActivityResponse> timeline(UUID id, CurrentUser user) {
        return activityService.timeline(Subject.SUBSCRIPTION, requireVisible(id, user).getId());
    }

    private void changeStatus(Subscription subscription, SubscriptionStatus next, BigDecimal acceptedAmount, String reason) {
        if (!subscription.getStatus().canBecome(next)) {
            throw invalidStatus(subscription, next);
        }
        if (subscriptions.changeStatus(subscription.getId(), subscription.getStatus(), next, acceptedAmount, reason) == 0) {
            throw new BusinessException(ErrorCode.CONCURRENT_CHANGE, "Someone else just changed this subscription");
        }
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
