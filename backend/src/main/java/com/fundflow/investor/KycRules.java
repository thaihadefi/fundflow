package com.fundflow.investor;

import com.fundflow.common.BusinessException;
import com.fundflow.common.ErrorCode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Picks the policy for an investor type and applies the rules shared by all types. */
@Component
public class KycRules {

    private static final int MAX_ANSWER_LENGTH = 500;
    private static final Set<String> COUNTRIES = Set.of(Locale.getISOCountries());
    /** A short demo list, not a real compliance source. */
    private static final Set<String> HIGH_RISK_COUNTRIES = Set.of("IR", "KP", "MM");

    private final Map<InvestorType, KycPolicy> policies = new EnumMap<>(InvestorType.class);

    /** Spring injects every KycPolicy bean, so a new investor type needs no change here. */
    public KycRules(List<KycPolicy> all) {
        all.forEach(policy -> policies.put(policy.type(), policy));
    }

    public List<FormField> fields(InvestorType type) {
        return policies.get(type).fields();
    }

    public List<ChecklistItem> checklist(InvestorType type, String country) {
        List<ChecklistItem> items = new ArrayList<>(policies.get(type).checklist());
        if (HIGH_RISK_COUNTRIES.contains(country)) {
            items.add(new ChecklistItem("ENHANCED_DUE_DILIGENCE", "Enhanced checks done for a high-risk country"));
        }
        return items;
    }

    /** Field keys a reviewer may comment on. */
    public Set<String> commentableKeys(InvestorType type) {
        Set<String> keys = fields(type).stream().map(FormField::key).collect(Collectors.toSet());
        keys.addAll(Set.of("legalName", "country", "investorType"));
        return keys;
    }

    public void requireCountry(String country) {
        if (!COUNTRIES.contains(country)) {
            throw invalid("country is not a known country code");
        }
    }

    /** Keeps only valid answers: every field answered, nothing unknown, dates in the past. */
    public Map<String, String> validateAnswers(InvestorType type, Map<String, String> answers) {
        Map<String, String> clean = new TreeMap<>();
        for (FormField field : fields(type)) {
            String answer = answers.get(field.key());
            if (answer == null || answer.isBlank()) {
                throw invalid(field.key() + " is required");
            }
            if (answer.length() > MAX_ANSWER_LENGTH) {
                throw invalid(field.key() + " is too long");
            }
            if (field.kind() == FormField.Kind.DATE) {
                requirePastDate(field.key(), answer.strip());
            }
            clean.put(field.key(), answer.strip());
        }
        if (!clean.keySet().containsAll(answers.keySet())) {
            throw invalid("details contains fields that do not belong to this investor type");
        }
        return clean;
    }

    private static void requirePastDate(String key, String value) {
        try {
            if (!LocalDate.parse(value).isBefore(LocalDate.now())) {
                throw invalid(key + " must be in the past");
            }
        } catch (DateTimeParseException e) {
            throw invalid(key + " must be a date like 1990-01-31");
        }
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.INVALID_REQUEST, message);
    }
}
