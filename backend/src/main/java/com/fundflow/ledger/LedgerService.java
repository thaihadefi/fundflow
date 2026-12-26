package com.fundflow.ledger;

import com.fundflow.fund.Fund;
import com.fundflow.fund.FundService;
import com.fundflow.ledger.dto.LedgerEntryResponse;
import com.fundflow.ledger.dto.ReconciliationResponse;
import com.fundflow.security.CurrentUser;
import com.fundflow.security.Role;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The history behind each fund's committed amount. The fund row says how much is committed now;
 * the ledger says how it got there.
 */
@Service
public class LedgerService {

    private final LedgerRepository entries;
    private final FundService fundService;

    public LedgerService(LedgerRepository entries, FundService fundService) {
        this.entries = entries;
        this.fundService = fundService;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordCommitment(UUID fundId, UUID subscriptionId, BigDecimal amount, BigDecimal committedAfter, UUID actorId) {
        entries.save(new LedgerEntry(fundId, subscriptionId, LedgerEntry.Type.COMMITMENT, amount, committedAfter, actorId));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordReversal(UUID fundId, UUID subscriptionId, BigDecimal amount, BigDecimal committedAfter, UUID actorId) {
        entries.save(new LedgerEntry(fundId, subscriptionId, LedgerEntry.Type.REVERSAL, amount.negate(), committedAfter, actorId));
    }

    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> list(UUID fundId, CurrentUser user) {
        return entries.findByFund(requireReadable(fundId, user).getId());
    }

    /** Checks that the ledger explains the fund's committed amount exactly. */
    @Transactional(readOnly = true)
    public ReconciliationResponse reconcile(UUID fundId, CurrentUser user) {
        return entries.reconcile(requireReadable(fundId, user).getId());
    }

    /** Compliance may read any fund's ledger, a manager only their own. */
    private Fund requireReadable(UUID fundId, CurrentUser user) {
        return user.role() == Role.COMPLIANCE
                ? fundService.requireVisible(fundId, user)
                : fundService.requireOwned(fundId, user);
    }
}
