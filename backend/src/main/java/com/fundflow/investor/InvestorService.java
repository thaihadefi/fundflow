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
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * The KYC workflow: the investor submits a profile, then Compliance approves it, rejects it, or
 * asks for changes. After changes are requested the investor edits, resubmits, and review starts again.
 */
@Service
@Transactional(readOnly = true)
public class InvestorService {

    private final DocumentService documents;
    private final InvestorRepository investors;
    private final ReviewCommentRepository comments;
    private final KycRules rules;
    private final ActivityService activityService;
    private final ApplicationEventPublisher events;

    public InvestorService(DocumentService documents, InvestorRepository investors, ReviewCommentRepository comments, KycRules rules,
            ActivityService activityService, ApplicationEventPublisher events) {
        this.documents = documents;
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
        return save(request, user, false);
    }

    /** Saves unfinished answers. Nothing is reviewed yet, so there is no timeline entry and no e-mail. */
    @Transactional
    public InvestorResponse draft(SubmitProfileRequest request, CurrentUser user) {
        return save(request, user, true);
    }

    private InvestorResponse save(SubmitProfileRequest request, CurrentUser user, boolean draft) {
        // 1. May this profile be edited now?
        Investor investor = investors.findLockedByUserId(user.id()).orElseGet(() -> new Investor(user.id()));
        boolean isNew = investor.getId() == null;
        if (!isNew) {
            requireVersion(investor, request.version());
        }
        boolean first = investor.getKycStatus() == KycStatus.DRAFT;
        if (!first && investor.getKycStatus() != KycStatus.CHANGES_REQUESTED) {
            throw new BusinessException(ErrorCode.INVALID_STATUS,
                    "The profile can only be edited when Compliance asks for changes");
        }

        // 2. Check the answers against the questions for this investor type, then save.
        rules.applyAnswers(investor, request, draft);
        try {
            investors.saveAndFlush(investor);
        } catch (DataIntegrityViolationException e) {
            // UNIQUE (user_id): the same user created a profile at the same moment.
            throw new BusinessException(ErrorCode.CONCURRENT_CHANGE, "A profile was just created; reload the page");
        }

        if (draft) {
            return toResponse(investor, false);
        }
        documents.checkSubmission(investor);

        // 3. The investor has answered Compliance's comments, so close them.
        openComments(investor).forEach(ReviewComment::resolve);
        publish(investor, first ? "SUBMITTED" : "RESUBMITTED", user, null, null);
        return toResponse(investor, false);
    }

    public List<InvestorSummary> list(KycStatus status) {
        if (status == KycStatus.DRAFT) {
            return List.of();
        }
        return investors.findByKycStatusOrderByCreatedAt(status).stream().map(InvestorSummary::from).toList();
    }

    public InvestorResponse getForReview(UUID id) {
        return toResponse(reviewProfile(id), true);
    }

    /** A draft is private to its investor, so for Compliance it does not exist yet. */
    private Investor reviewProfile(UUID id) {
        Investor investor = require(id);
        if (investor.getKycStatus() == KycStatus.DRAFT) {
            throw notFound();
        }
        return investor;
    }

    public List<KycPolicy.Document> requirements(InvestorType type) {
        return rules.documents(type);
    }

    @Transactional
    public InvestorResponse upload(String type, MultipartFile file, CurrentUser user) {
        // Submission takes this same lock, so the files cannot change after review starts.
        Investor investor = investors.findLockedByUserId(user.id()).orElseThrow(() ->
                new BusinessException(ErrorCode.INVALID_REQUEST, "Save a draft before uploading documents"));
        if (investor.getKycStatus() != KycStatus.DRAFT && investor.getKycStatus() != KycStatus.CHANGES_REQUESTED) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "This profile cannot be edited");
        }
        documents.upload(investor, type, file);
        return toResponse(investor, false);
    }

    DocumentService.Download download(UUID id, String type, CurrentUser user) {
        requireReadable(id, user);
        return documents.read(id, type);
    }

    /** The UPDATE decides whether 24 hours have passed, so two reviewers cannot both send one. */
    @Transactional
    public InvestorResponse remind(UUID id, CurrentUser reviewer) {
        Investor investor = reviewProfile(id);
        if (investor.getKycStatus() != KycStatus.CHANGES_REQUESTED) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "No changes are pending");
        }
        if (investors.remind(id, investor.getVersion()) == 0) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "A reminder was already sent today");
        }
        publish(investor, "REMINDED", reviewer, null, new Notice(investor.getUserId(),
                "Profile reminder", "Please update and resubmit your profile."));
        return toResponse(investor, true);
    }

    /** The reviewer must confirm exactly the checks this investor needs, no more and no fewer. */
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

    /** Sends the profile back with one or more comments, each attached to a field. */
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
        requireReadable(id, user);
        return activityService.timeline(Subject.INVESTOR, id);
    }

    private void requireReadable(UUID id, CurrentUser user) {
        Investor investor = user.role() == Role.COMPLIANCE ? reviewProfile(id) : require(id);
        if (user.role() != Role.COMPLIANCE && !investor.getUserId().equals(user.id())) {
            throw notFound();
        }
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

    private static void requireVersion(Investor investor, Long versionSeen) {
        // Covers a change made while the profile was open. A change made during this
        // transaction is caught by @Version when the update is written.
        if (versionSeen == null || investor.getVersion() != versionSeen) {
            throw new BusinessException(ErrorCode.CONCURRENT_CHANGE, "The profile changed since you opened it; reload it");
        }
    }

    /** Every review decision starts here: right version, and still waiting for review. */
    private Investor requireReviewable(UUID id, long versionSeen) {
        Investor investor = reviewProfile(id);
        requireVersion(investor, versionSeen);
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

    /** The checklist is internal to Compliance, so the investor gets an empty one. */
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
                documents.list(investor),
                open,
                forCompliance ? rules.checklist(investor.getInvestorType(), investor.getCountry()) : List.of(),
                forCompliance ? investor.getConfirmedChecklist() : List.of());
    }

    private static BusinessException notFound() {
        return new BusinessException(ErrorCode.NOT_FOUND, "Investor profile not found");
    }
}
