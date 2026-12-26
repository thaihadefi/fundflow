package com.fundflow.investor.dto;

import com.fundflow.investor.Investor;
import com.fundflow.investor.InvestorType;
import com.fundflow.investor.KycStatus;
import java.util.UUID;

public record InvestorSummary(UUID id, String legalName, String country, InvestorType investorType, KycStatus kycStatus) {

    public static InvestorSummary from(Investor investor) {
        return new InvestorSummary(investor.getId(), investor.getLegalName(), investor.getCountry(),
                investor.getInvestorType(), investor.getKycStatus());
    }
}
