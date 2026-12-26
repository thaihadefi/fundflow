package com.fundflow.investor;

import com.fundflow.activity.ActivityResponse;
import com.fundflow.activity.ActivityService;
import com.fundflow.common.BusinessException;
import com.fundflow.common.ErrorCode;
import com.fundflow.common.WorkflowEvent;
import com.fundflow.common.WorkflowEvent.Notice;
import com.fundflow.common.WorkflowEvent.Subject;
import com.fundflow.investor.dto.InvestorResponse;
import com.fundflow.investor.dto.InvestorResponse.OpenComment;
import com.fundflow.investor.dto.InvestorSummary;
import com.fundflow.investor.dto.ReviewRequests;
import com.fundflow.investor.dto.SubmitProfileRequest;
import com.fundflow.security.CurrentUser;
import com.fundflow.security.Role;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class InvestorService {

    private final InvestorRepository investors;
    private final ReviewCommentRepository comments;
    private final KycRules rules;
    private final ActivityService activityService;
    private final ApplicationEventPublisher events;

    public InvestorService(InvestorRepository investors, ReviewCommentRepository comments, KycRules rules,
            ActivityService activityService, ApplicationEventPublisher events) {
        this.investors = investors;
        this.comments = comments;
        this.rules = rules;
        this.activityService = activityService;
        this.events = events;
    }

    public List<FormField> form(InvestorType type) {
        return rules.fields(type);
    }

    public InvestorResponse getMine(CurrentUser user) {
        return toResponse(requireByUser(user.id()), false);
    }

    /** First submission, or a resubmission after Compliance asked for changes. */
    @Transactional
    public InvestorResponse submitMine(SubmitProfileRequest request, CurrentUser user) {
        Investor investor = investors.findByUserId(user.id()).orElseGet(() -> new Investor(user.id()));
        boolean isNew = investor.getId() == null;
        if (!isNew && investor.getKycStatus() != KycStatus.CHANGES_REQUESTED) {
            throw new BusinessException(ErrorCode.INVALID_STATUS,
                    "The profile can only be edited when Compliance asks for changes");
        }
        rules.requireCountry(request.country());
        Map<String, String> answers = rules.validateAnswers(request.investorType(), request.details());
        investor.submit(request.legalName().strip(), request.country(), request.investorType(), answers);
        try {
            investors.saveAndFlush(investor);
        } catch (DataIntegrityViolationException e) {
            // UNIQUE (user_id): the same user created a profile at the same moment.
            throw new BusinessException(ErrorCode.CONCURRENT_CHANGE, "A profile was just created; reload the page");
        }
        openComments(investor).forEach(ReviewComment::resolve);
        publish(investor, isNew ? "SUBMITTED" : "RESUBMITTED", user, null, null);
        return toResponse(investor, false);
    }

    public List<InvestorSummary> list(KycStatus status) {
        return investors.findByKycStatusOrderByCreatedAt(status).stream().map(InvestorSummary::from).toList();
    }

    public InvestorResponse getForReview(UUID id) {
        return toResponse(require(id), true);
    }

    @Transactional
    public InvestorResponse approve(UUID id, ReviewRequests.Approve request, CurrentUser reviewer) {
        Investor investor = requireReviewable(id, request.version());
        Set<String> required = rules.checklist(investor.getInvestorType(), investor.getCountry()).stream()
                .map(ChecklistItem::code)
                .collect(Collectors.toSet());
        if (!required.equals(request.confirmedChecklist())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Every checklist item must be confirmed");
        }
        investor.approve(required.stream().sorted().toList());
        return finishReview(investor, "APPROVED", reviewer, null,
                "Your profile is approved", "You can now subscribe to open funds.");
    }

    @Transactional
    public InvestorResponse requestChanges(UUID id, ReviewRequests.RequestChanges request, CurrentUser reviewer) {
        Investor investor = requireReviewable(id, request.version());
        Set<String> allowed = rules.commentableKeys(investor.getInvestorType());
        for (ReviewRequests.Comment comment : request.comments()) {
            if (!allowed.contains(comment.field())) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST, "Unknown field: " + comment.field());
            }
            comments.save(new ReviewComment(id, comment.field(), comment.message().strip(), reviewer.id()));
        }
        investor.requestChanges();
        return finishReview(investor, "CHANGES_REQUESTED", reviewer, request.comments().size() + " field(s) to fix",
                "Your profile needs changes", "Compliance left comments on your profile. Please update it and resubmit.");
    }

    @Transactional
    public InvestorResponse reject(UUID id, ReviewRequests.Reject request, CurrentUser reviewer) {
        Investor investor = requireReviewable(id, request.version());
        investor.reject(request.reason().strip());
        return finishReview(investor, "REJECTED", reviewer, investor.getRejectReason(),
                "Your profile was rejected", "Reason: " + investor.getRejectReason());
    }

    public List<ActivityResponse> timeline(UUID id, CurrentUser user) {
        Investor investor = require(id);
        if (user.role() != Role.COMPLIANCE && !investor.getUserId().equals(user.id())) {
            throw notFound();
        }
        return activityService.timeline(Subject.INVESTOR, id);
    }

    public Investor require(UUID id) {
        return investors.findById(id).orElseThrow(InvestorService::notFound);
    }

    /** Used by subscriptions: one approved profile is valid for every fund. */
    public Investor requireApproved(UUID userId) {
        return investors.findByUserId(userId)
                .filter(investor -> investor.getKycStatus() == KycStatus.APPROVED)
                .orElseThrow(() -> new BusinessException(ErrorCode.KYC_NOT_APPROVED,
                        "Your profile must be approved by Compliance first"));
    }

    private Investor requireByUser(UUID userId) {
        return investors.findByUserId(userId).orElseThrow(InvestorService::notFound);
    }

    private Investor requireReviewable(UUID id, long versionSeen) {
        Investor investor = require(id);
        // Covers a change made while the reviewer was reading. A change made during this
        // transaction is caught by @Version when the update is written.
        if (investor.getVersion() != versionSeen) {
            throw new BusinessException(ErrorCode.CONCURRENT_CHANGE, "The profile changed since you opened it; reload it");
        }
        if (investor.getKycStatus() != KycStatus.PENDING) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "The profile is not waiting for review");
        }
        return investor;
    }

    private InvestorResponse finishReview(Investor investor, String action, CurrentUser reviewer, String note,
            String title, String text) {
        investors.saveAndFlush(investor);
        publish(investor, action, reviewer, note, new Notice(investor.getUserId(), title, text));
        return toResponse(investor, true);
    }

    private void publish(Investor investor, String action, CurrentUser actor, String note, Notice notice) {
        events.publishEvent(new WorkflowEvent(Subject.INVESTOR, investor.getId(), action, actor.id(), note, notice));
    }

    private List<ReviewComment> openComments(Investor investor) {
        return comments.findByInvestorIdAndResolvedAtIsNullOrderByCreatedAt(investor.getId());
    }

    private InvestorResponse toResponse(Investor investor, boolean forCompliance) {
        List<OpenComment> open = openComments(investor).stream()
                .map(comment -> new OpenComment(comment.getFieldKey(), comment.getMessage()))
                .toList();
        return new InvestorResponse(
                investor.getId(),
                investor.getLegalName(),
                investor.getCountry(),
                investor.getInvestorType(),
                investor.getDetails(),
                investor.getKycStatus(),
                investor.getRejectReason(),
                investor.getVersion(),
                rules.fields(investor.getInvestorType()),
                open,
                forCompliance ? rules.checklist(investor.getInvestorType(), investor.getCountry()) : List.of(),
                forCompliance ? investor.getConfirmedChecklist() : List.of());
    }

    private static BusinessException notFound() {
        return new BusinessException(ErrorCode.NOT_FOUND, "Investor profile not found");
    }
}
