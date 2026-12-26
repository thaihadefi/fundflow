package com.fundflow.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundflow.common.WorkflowEvent.Notice;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class EmailTemplateTest {

    private final EmailTemplate template =
            new EmailTemplate(new ClassPathResource("email/layout.html"), "https://fundflow.example");

    private static OutboxMessage message(String body, String path) {
        return new OutboxMessage(new Notice(UUID.randomUUID(), "Your subscription was accepted", body), path);
    }

    @Test
    void showsTitleTextAndLinkInBothVersions() {
        OutboxMessage message = message("Fund: Mekong\nAccepted amount: $5", "/subscriptions/1");
        assertThat(template.html(message)).contains("Your subscription was accepted", "Fund: Mekong", "Accepted amount: $5",
                "href=\"https://fundflow.example/subscriptions/1\"").doesNotContain("{{");
        assertThat(template.text(message)).contains("Fund: Mekong", "https://fundflow.example/subscriptions/1");
    }

    @Test
    void textTypedByUsersCannotAddHtml() {
        assertThat(template.html(message("Reason: <a href='https://bad.example'>click</a>", null)))
                .doesNotContain("<a ").contains("&lt;a href=");
    }

    @Test
    void theResetCodeStandsOutAndHasNoLink() {
        assertThat(template.html(message("Use this code:\n012345\nIt expires in 10 minutes.", null)))
                .containsPattern("font-size:32px[^>]*>012345<").doesNotContain("Open in FundFlow");
    }
}
