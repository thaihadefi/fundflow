package com.fundflow.support;

import com.fundflow.common.Currency;
import com.fundflow.fund.FundService;
import com.fundflow.fund.dto.CreateFundRequest;
import com.fundflow.investor.ChecklistItem;
import com.fundflow.investor.InvestorService;
import com.fundflow.investor.InvestorType;
import com.fundflow.investor.dto.InvestorResponse;
import com.fundflow.investor.dto.ReviewRequests;
import com.fundflow.investor.dto.SubmitProfileRequest;
import com.fundflow.security.AppUser;
import com.fundflow.security.AppUserRepository;
import com.fundflow.security.CurrentUser;
import com.fundflow.security.Role;
import com.fundflow.subscription.SubscriptionService;
import com.fundflow.subscription.dto.SubmitRequest;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** Builds starting situations through the real services, so they obey the same rules as production. */
public class TestData {

    public static final Map<String, String> INDIVIDUAL_DETAILS =
            Map.of("dateOfBirth", "1990-01-31", "occupation", "Engineer", "sourceOfFunds", "Salary");

    private final JdbcClient db;
    private final AppUserRepository users;
    private final FundService funds;
    private final InvestorService investors;
    private final SubscriptionService subscriptions;

    public TestData(JdbcClient db, AppUserRepository users, FundService funds, InvestorService investors,
            SubscriptionService subscriptions) {
        this.db = db;
        this.users = users;
        this.funds = funds;
        this.investors = investors;
        this.subscriptions = subscriptions;
    }

    @Transactional
    public void clear() {
        // A failed cleanup rolls back the trigger change along with the TRUNCATE.
        db.sql("ALTER TABLE ledger_entry DISABLE TRIGGER ledger_no_truncate").update();
        db.sql("TRUNCATE login_attempts, password_reset, app_user CASCADE").update();
        db.sql("ALTER TABLE ledger_entry ENABLE TRIGGER ledger_no_truncate").update();
    }

    public CurrentUser user(Role role) {
        String email = role.name().toLowerCase() + "-" + UUID.randomUUID() + "@test.example";
        return new CurrentUser(users.save(new AppUser(email, "unused", role)));
    }

    public static org.springframework.mock.web.MockMultipartFile image(String name) {
        byte[] png = java.util.Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=");
        return new org.springframework.mock.web.MockMultipartFile("file", name, "application/octet-stream", png);
    }

    public long draftWithFiles(CurrentUser investor, InvestorType type) {
        InvestorResponse draft = investors.draft(new SubmitProfileRequest(null, null, type, Map.of(), null), investor);
        for (var document : draft.documents()) {
            investors.upload(document.type(), image("example.png"), investor);
        }
        return draft.version();
    }

    public CurrentUser approvedInvestor() {
        CurrentUser investor = user(Role.INVESTOR);
        InvestorResponse mine = investors.submitMine(
                new SubmitProfileRequest("Test Investor", "VN", InvestorType.INDIVIDUAL, INDIVIDUAL_DETAILS,
                        draftWithFiles(investor, InvestorType.INDIVIDUAL)), investor);
        CurrentUser compliance = user(Role.COMPLIANCE);
        InvestorResponse review = investors.getForReview(mine.id());
        investors.approve(mine.id(), new ReviewRequests.Approve(review.version(),
                review.checklist().stream().map(ChecklistItem::code).collect(Collectors.toSet())), compliance);
        return investor;
    }

    public UUID openFund(CurrentUser manager, String hardCap) {
        UUID id = funds.create(new CreateFundRequest("Test Fund", Currency.USD, new BigDecimal(hardCap), BigDecimal.ONE), manager).id();
        funds.open(id, manager);
        return id;
    }

    public UUID submitted(CurrentUser investor, UUID fundId, String amount) {
        return subscriptions.submit(new SubmitRequest(fundId, new BigDecimal(amount)), UUID.randomUUID().toString(), investor)
                .subscription().id();
    }

    /** A subscription that only needs the fund manager's decision. */
    public UUID readyToAccept(CurrentUser investor, UUID fundId, String amount) {
        UUID id = submitted(investor, fundId, amount);
        subscriptions.approve(id, 0, user(Role.COMPLIANCE));
        return id;
    }

    public BigDecimal committed(UUID fundId) {
        return db.sql("SELECT committed_amount FROM fund WHERE id = ?").param(fundId).query(BigDecimal.class).single();
    }

    public BigDecimal ledgerTotal(UUID fundId) {
        return db.sql("SELECT COALESCE(SUM(amount), 0) FROM ledger_entry WHERE fund_id = ?")
                .param(fundId).query(BigDecimal.class).single();
    }

    public int count(String table) {
        return db.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
    }
}
