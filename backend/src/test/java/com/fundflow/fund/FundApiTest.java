package com.fundflow.fund;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundflow.security.CurrentUser;
import com.fundflow.security.Role;
import com.fundflow.support.Api;
import com.fundflow.support.IntegrationTest;
import com.fundflow.support.TestData;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class FundApiTest {

    private static final String FUND = "{\"name\": \"Growth I\", \"currency\": \"USD\", \"hardCap\": 100000000, \"minTicket\": 1000000}";

    @Autowired Api api;
    @Autowired TestData data;
    @Autowired JdbcClient db;

    CurrentUser manager;

    @BeforeEach
    void setUp() {
        data.clear();
        manager = data.user(Role.FUND_MANAGER);
    }

    @Test
    void requiresSupportedCurrencyAndWholeDong() throws Exception {
        for (String body : java.util.List.of(
                FUND.replace("\"currency\": \"USD\", ", ""),
                FUND.replace("USD", "JPY"),
                FUND.replace("USD", "VND").replace("100000000,", "100000000.01,"),
                FUND.replace("USD", "VND").replace("1000000}", "1000000.01}"))) {
            api.post(manager, "/funds", body).andExpect(status().isBadRequest());
        }
    }

    private String createFund() throws Exception {
        String body = api.post(manager, "/funds", FUND).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.id");
    }

    @Test
    void goesFromDraftToOpenToClosedOnly() throws Exception {
        String id = createFund();
        api.post(manager, "/funds/" + id + "/close", "").andExpect(status().isConflict());
        api.post(manager, "/funds/" + id + "/open", "").andExpect(jsonPath("$.data.status").value("OPEN"));
        api.post(manager, "/funds/" + id + "/open", "").andExpect(status().isConflict());
        api.post(manager, "/funds/" + id + "/close", "").andExpect(jsonPath("$.data.status").value("CLOSED"));
        api.post(manager, "/funds/" + id + "/open", "").andExpect(status().isConflict());
    }

    @Test
    void draftIsHiddenFromEveryoneElse() throws Exception {
        String id = createFund();
        CurrentUser other = data.user(Role.FUND_MANAGER);
        api.get(other, "/funds/" + id).andExpect(status().isNotFound());
        api.get(other, "/funds").andExpect(jsonPath("$.data.length()").value(0));
        api.post(other, "/funds/" + id + "/open", "").andExpect(status().isNotFound());
        api.get(manager, "/funds").andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void onlyFundManagersCreateFunds() throws Exception {
        api.post(data.user(Role.INVESTOR), "/funds", FUND)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void invalidAmountsAreRefused() throws Exception {
        api.post(manager, "/funds", "{\"name\": \"X\", \"currency\": \"USD\", \"hardCap\": -1, \"minTicket\": 1}").andExpect(status().isBadRequest());
        api.post(manager, "/funds", "{\"name\": \"X\", \"currency\": \"USD\", \"hardCap\": 10, \"minTicket\": 0.001}").andExpect(status().isBadRequest());
        api.post(manager, "/funds", "{\"name\": \"X\", \"currency\": \"USD\", \"hardCap\": 10, \"minTicket\": 11}").andExpect(status().isBadRequest());
    }

    @Test
    void databaseRefusesToExceedTheCapEvenWithoutTheApplication() {
        UUID id = data.openFund(manager, "100");
        assertThatThrownBy(() -> db.sql("UPDATE fund SET committed_amount = 101 WHERE id = ?").param(id).update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fund_committed_within_cap");
    }
}
