package com.fundflow.investor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fundflow.investor.dto.SubmitProfileRequest;
import com.fundflow.security.CurrentUser;
import com.fundflow.security.Role;
import com.fundflow.support.Api;
import com.fundflow.support.IntegrationTest;
import com.fundflow.support.Race;
import com.fundflow.support.TestData;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Privacy, evidence and correction rules across the profile lifecycle. */
@IntegrationTest
class ProfileDocumentsTest {
    static final String MINE = "/investors/me";
    static final String DRAFT = MINE + "/draft";
    static final String EMPTY = "{\"investorType\":\"INDIVIDUAL\"}";
    static final String COMPLETE = """
            {"investorType":"INDIVIDUAL","legalName":"An","country":"VN","version":%d,
             "details":{"occupation":"Teacher","dateOfBirth":"1990-02-12","sourceOfFunds":"Salary"}}
            """;
    @Autowired Api api;
    @Autowired TestData data;
    @Autowired InvestorService profiles;
    @Autowired MockMvc mvc;
    @Autowired JdbcClient db;
    CurrentUser owner;
    CurrentUser reviewer;

    @BeforeEach
    void setup() {
        data.clear();
        owner = data.user(Role.INVESTOR);
        reviewer = data.user(Role.COMPLIANCE);
    }

    ResultActions upload(String type, MockMultipartFile file) throws Exception {
        return mvc.perform(multipart(HttpMethod.PUT, "/api/v1/investors/me/documents/" + type)
                .file(file).with(user(owner)).with(csrf()));
    }

    @Test
    void draftsArePrivateAndRequireKnownFieldsAndCountries() throws Exception {
        upload("PHOTO_ID", TestData.image("pic")).andExpect(status().isBadRequest());
        for (String field : List.of("\"country\":\"ZZ\"", "\"details\":{\"unknown\":null}",
                "\"details\":{\"occupation\":\"" + "x".repeat(501) + "\"}")) {
            api.put(owner, DRAFT, "{" + field + "," + EMPTY.substring(1)).andExpect(status().isBadRequest());
        }
        api.put(owner, DRAFT, EMPTY).andExpect(jsonPath("$.data.kycStatus").value("DRAFT"))
                .andExpect(jsonPath("$.data.fields.length()").value(3))
                .andExpect(jsonPath("$.data.documents[0].type").value("PHOTO_ID"))
                .andExpect(jsonPath("$.data.documents[0].size").isEmpty());
        api.put(owner, DRAFT, EMPTY).andExpect(jsonPath("$.code").value("CONCURRENT_CHANGE"));
        api.get(owner, "/investors/documents?type=INSTITUTION")
                .andExpect(jsonPath("$.data[1].type").value("OWNER_ID"));
        String path = "/investors/" + profiles.getMine(owner).id();
        api.get(reviewer, "/investors?status=DRAFT").andExpect(jsonPath("$.data.length()").value(0));
        api.get(reviewer, path).andExpect(status().isNotFound());
        api.get(reviewer, path + "/activity").andExpect(status().isNotFound());
        api.put(owner, MINE, COMPLETE.formatted(0)).andExpect(jsonPath("$.msg").value("Please upload Government-issued photo ID"));
        upload("PHOTO_ID", TestData.image("pic")).andExpect(status().isOk());
        api.get(reviewer, path + "/documents/PHOTO_ID").andExpect(status().isNotFound());
        api.put(owner, MINE, COMPLETE.formatted(0)).andExpect(jsonPath("$.msg").value("Please upload Proof of address"));
        assertThat(data.count("activity")).isZero();
        assertThat(data.count("outbox_message")).isZero();
    }

    @Test
    void signaturesDecideTheFormatAndReplacementKeepsOnlyOneFile() throws Exception {
        api.put(owner, DRAFT, EMPTY).andExpect(status().isOk());
        upload("OWNER_ID", TestData.image("file")).andExpect(status().isBadRequest());
        for (byte[] bytes : List.of(new byte[0], "text".getBytes(), new byte[5242881])) {
            upload("PHOTO_ID", new MockMultipartFile("file", "pic.pdf", "application/pdf", bytes))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        String path = "/investors/" + profiles.getMine(owner).id() + "/documents/PHOTO_ID";
        upload("PHOTO_ID", TestData.image("ảnh.pdf")).andExpect(status().isOk());
        api.get(owner, path).andExpect(content().contentType("image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline")));
        upload("PHOTO_ID", new MockMultipartFile("file", "doc", "text/plain", "%PDF-1.7".getBytes()))
                .andExpect(status().isOk());
        api.get(owner, path).andExpect(content().contentType("application/pdf"));
        upload("PHOTO_ID", new MockMultipartFile("file", "doc", "text/plain", new byte[]{-1,-40,-1}))
                .andExpect(status().isOk());
        api.get(owner, path).andExpect(content().contentType("image/jpeg"));
        api.get(data.user(Role.INVESTOR), path).andExpect(status().isNotFound());
        api.get(data.user(Role.FUND_MANAGER), path).andExpect(status().isNotFound());
        assertThat(data.count("investor_document")).isOne();
    }

    @Test
    void changingTypeDropsOldDocumentsOnlyOnSubmission() throws Exception {
        data.draftWithFiles(owner, InvestorType.INSTITUTION);
        api.put(owner, DRAFT, "{\"version\":0," + EMPTY.substring(1)).andExpect(status().isOk());
        for (String type : List.of("PHOTO_ID", "PROOF_OF_ADDRESS")) {
            upload(type, TestData.image("pic")).andExpect(status().isOk());
        }
        assertThat(data.count("investor_document")).isEqualTo(4);
        api.put(owner, MINE, COMPLETE.formatted(1)).andExpect(status().isOk());
        assertThat(data.count("investor_document")).isEqualTo(2);
    }

    @Test
    void uploadEitherPrecedesSubmissionOrIsRefused() throws Exception {
        long version = data.draftWithFiles(owner, InvestorType.INDIVIDUAL);
        var request = new SubmitProfileRequest("An", "VN", InvestorType.INDIVIDUAL, TestData.INDIVIDUAL_DETAILS, version);
        var results = Race.run(List.of(
                () -> profiles.upload("PHOTO_ID", TestData.image("replacement"), owner).kycStatus().name(),
                () -> profiles.submitMine(request, owner).kycStatus().name()));
        assertThat(results.get(1)).isEqualTo("PENDING");
        assertThat(results.getFirst()).isIn("DRAFT", "INVALID_STATUS");
        var profile = profiles.getMine(owner);
        assertThat(profile.documents().getFirst().fileName())
                .isEqualTo(results.getFirst().equals("DRAFT") ? "replacement" : "example.png");
        upload("PHOTO_ID", TestData.image("late")).andExpect(status().isConflict());
        api.get(reviewer, "/investors/" + profile.id() + "/documents/PHOTO_ID").andExpect(status().isOk());
    }

    @Test
    void documentCommentsAndRemindersSurviveDraftEditsAndResetForANewReview() throws Exception {
        data.draftWithFiles(owner, InvestorType.INDIVIDUAL);
        String path = "/investors/" + profiles.getMine(owner).id();
        String changes = """
                {"version":%d,"comments":[{"field":"PHOTO_ID","message":"Please replace it"}]}
                """;
        api.put(owner, MINE, COMPLETE.formatted(0)).andExpect(status().isOk());
        api.post(reviewer, path + "/remind", "").andExpect(status().isConflict());
        api.post(reviewer, path + "/request-changes", changes.formatted(1)).andExpect(status().isOk());
        var id = profiles.getMine(owner).id();
        var results = Race.run(List.of(() -> profiles.remind(id, reviewer).kycStatus().name(),
                () -> profiles.remind(id, reviewer).kycStatus().name()));
        assertThat(results).containsExactlyInAnyOrder("INVALID_STATUS", "CHANGES_REQUESTED");
        assertThat(data.count("outbox_message")).isEqualTo(2);
        assertThat(profiles.timeline(id, reviewer).getLast().action()).isEqualTo("REMINDED");
        api.put(owner, DRAFT, "{\"version\":2," + EMPTY.substring(1))
                .andExpect(jsonPath("$.data.kycStatus").value("CHANGES_REQUESTED"))
                .andExpect(jsonPath("$.data.openComments[0].field").value("PHOTO_ID"));
        upload("PHOTO_ID", TestData.image("new")).andExpect(status().isOk());
        api.post(reviewer, path + "/remind", "").andExpect(jsonPath("$.msg").value("A reminder was already sent today"));
        db.sql("UPDATE investor SET reminded_at = now() - interval '24 hours'").update();
        api.post(reviewer, path + "/remind", "").andExpect(jsonPath("$.data.version").value(3));
        api.put(owner, MINE, COMPLETE.formatted(3)).andExpect(status().isOk());
        api.post(reviewer, path + "/request-changes", changes.formatted(4)).andExpect(status().isOk());
        api.post(reviewer, path + "/remind", "").andExpect(status().isOk());
    }
}
