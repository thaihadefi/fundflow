package com.fundflow.subscription;

import com.fundflow.fund.FundService;
import com.fundflow.security.CurrentUser;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Exports one manager's fund, escaping user text before a spreadsheet opens it. */
@Service
class SubscriptionExport {
    private final FundService funds;
    private final SubscriptionService subscriptions;

    SubscriptionExport(FundService funds, SubscriptionService subscriptions) {
        this.funds = funds;
        this.subscriptions = subscriptions;
    }

    @Transactional(readOnly = true)
    public String csv(UUID id, CurrentUser manager) {
        funds.requireOwned(id, manager);
        StringBuilder csv = new StringBuilder("Investor,Status,Currency,Requested,Accepted,Sent,Reason\r\n");
        for (var row : subscriptions.list(manager, id)) {
            csv.append(cell(row.investorName())).append(',').append(row.status()).append(',')
                    .append(row.currency()).append(',')
                    .append(row.requestedAmount().toPlainString()).append(',')
                    .append(row.acceptedAmount() == null ? "" : row.acceptedAmount().toPlainString()).append(',')
                    .append(row.createdAt()).append(',').append(cell(row.reason())).append("\r\n");
        }
        return csv.toString();
    }

    private static String cell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        if ("=+-@\t\r".indexOf(value.charAt(0)) >= 0) {
            value = "'" + value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
