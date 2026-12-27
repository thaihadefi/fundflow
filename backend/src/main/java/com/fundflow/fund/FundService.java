package com.fundflow.fund;

import com.fundflow.common.BusinessException;
import com.fundflow.common.ErrorCode;
import com.fundflow.common.Money;
import com.fundflow.fund.dto.CreateFundRequest;
import com.fundflow.fund.dto.FundResponse;
import com.fundflow.security.CurrentUser;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Funds and their capacity. DRAFT -> OPEN -> CLOSED; only an open fund can gain or release capacity. */
@Service
@Transactional(readOnly = true)
public class FundService {

    private final FundRepository funds;

    public FundService(FundRepository funds) {
        this.funds = funds;
    }

    public List<FundResponse> list(CurrentUser user) {
        return funds.findVisibleTo(user.id()).stream()
                .map(fund -> FundResponse.from(fund, user.id()))
                .toList();
    }

    public FundResponse get(UUID id, CurrentUser user) {
        return FundResponse.from(requireVisible(id, user), user.id());
    }

    @Transactional
    public FundResponse create(CreateFundRequest request, CurrentUser user) {
        Money.validate(request.hardCap(), request.currency());
        Money.validate(request.minTicket(), request.currency());
        if (request.minTicket().compareTo(request.hardCap()) > 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "minTicket must not exceed hardCap");
        }
        Fund fund = new Fund(user.id(), request.name().strip(), request.currency(), request.hardCap(), request.minTicket());
        return FundResponse.from(funds.save(fund), user.id());
    }

    @Transactional
    public FundResponse open(UUID id, CurrentUser user) {
        return changeStatus(id, FundStatus.DRAFT, FundStatus.OPEN, user);
    }

    @Transactional
    public FundResponse close(UUID id, CurrentUser user) {
        return changeStatus(id, FundStatus.OPEN, FundStatus.CLOSED, user);
    }

    private FundResponse changeStatus(UUID id, FundStatus expected, FundStatus next, CurrentUser user) {
        requireOwned(id, user);
        if (funds.changeStatus(id, expected, next) == 0) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "Only a fund in status " + expected + " can become " + next);
        }
        return get(id, user);
    }

    /**
     * Uses capacity, or refuses. MANDATORY: the caller's status change and this must succeed or
     * fail together, so there has to be a transaction already.
     *
     * @return the committed amount after the change
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public BigDecimal commitCapacity(UUID fundId, BigDecimal amount) {
        if (funds.commit(fundId, amount) == 0) {
            // Nothing was updated. Read the fund only to explain why; the decision is already made.
            Fund fund = require(fundId);
            requireOpen(fund);
            throw new BusinessException(ErrorCode.CAPACITY_EXCEEDED,
                    "There is not enough room left under the hard cap");
        }
        // Safe to read back: this transaction holds the row lock until it ends.
        return funds.findCommittedAmount(fundId);
    }

    /** Gives capacity back; the counterpart of {@link #commitCapacity}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public BigDecimal releaseCapacity(UUID fundId, BigDecimal amount) {
        if (funds.release(fundId, amount) == 0) {
            throw new BusinessException(ErrorCode.FUND_NOT_OPEN, "The fund is closed, so its commitments are final");
        }
        return funds.findCommittedAmount(fundId);
    }

    public Fund require(UUID id) {
        return funds.findById(id).orElseThrow(FundService::notFound);
    }

    /** Drafts are visible only to their manager. Others get 404, which does not reveal that the draft exists. */
    public Fund requireVisible(UUID id, CurrentUser user) {
        Fund fund = require(id);
        if (fund.getStatus() == FundStatus.DRAFT && !fund.getManagerId().equals(user.id())) {
            throw notFound();
        }
        return fund;
    }

    /** For actions only the fund's own manager may do. */
    public Fund requireOwned(UUID id, CurrentUser user) {
        Fund fund = require(id);
        if (!fund.getManagerId().equals(user.id())) {
            throw notFound();
        }
        return fund;
    }

    public static void requireOpen(Fund fund) {
        if (fund.getStatus() != FundStatus.OPEN) {
            throw new BusinessException(ErrorCode.FUND_NOT_OPEN, "The fund is not open");
        }
    }

    private static BusinessException notFound() {
        return new BusinessException(ErrorCode.NOT_FOUND, "Fund not found");
    }
}
