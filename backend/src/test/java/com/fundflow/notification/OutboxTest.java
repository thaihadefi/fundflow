package com.fundflow.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.fundflow.common.BusinessException;
import com.fundflow.notification.OutboxMessage.Status;
import com.fundflow.security.CurrentUser;
import com.fundflow.security.Role;
import com.fundflow.subscription.SubscriptionService;
import com.fundflow.support.IntegrationTest;
import com.fundflow.support.Race;
import com.fundflow.support.TestData;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessagePreparator;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@IntegrationTest
class OutboxTest {

    @Autowired NotificationService notifications;
    @Autowired OutboxRepository outbox;
    @Autowired SubscriptionService subscriptions;
    @Autowired TestData data;
    @Autowired JdbcClient db;
    @MockitoBean JavaMailSender mailSender;

    CurrentUser manager;
    CurrentUser investor;

    @BeforeEach
    void setUp() {
        data.clear();
        manager = data.user(Role.FUND_MANAGER);
        investor = data.approvedInvestor();
        db.sql("DELETE FROM outbox_message").update();
    }

    private UUID ready(String cap) {
        UUID id = data.readyToAccept(investor, data.openFund(manager, cap), "80");
        db.sql("DELETE FROM outbox_message").update();
        return id;
    }

    @Autowired com.fundflow.security.PasswordService passwords;

    @Test
    void deliveredResetMailNoLongerContainsTheCode() {
        passwords.forgot(investor.getUsername());
        assertThat(notifications.sendNext()).isTrue();
        assertThat(outbox.findAll()).extracting(OutboxMessage::getBody).containsExactly("[removed]");
    }

    @Test
    void acceptanceQueuesAnEmailThatIsSentLater() {
        subscriptions.accept(ready("100"), new BigDecimal("80"), 1, manager);
        verifyNoInteractions(mailSender);
        assertThat(notifications.sendNext()).isTrue();
        verify(mailSender).send(any(MimeMessagePreparator.class));
        assertThat(outbox.findAll()).extracting(OutboxMessage::getStatus).containsExactly(Status.SENT);
        assertThat(notifications.sendNext()).isFalse();
    }

    @Test
    void refusedAcceptanceQueuesNothing() {
        UUID id = ready("50");
        assertThatThrownBy(() -> subscriptions.accept(id, new BigDecimal("80"), 1, manager))
                .isInstanceOf(BusinessException.class);
        assertThat(outbox.count()).isZero();
    }

    @Test
    void failedSendingIsRetriedLaterAndEventuallyGivesUp() {
        doThrow(new MailSendException("down")).when(mailSender).send(any(MimeMessagePreparator.class));
        subscriptions.accept(ready("100"), new BigDecimal("80"), 1, manager);
        assertThat(notifications.sendNext()).isTrue();
        assertThat(notifications.sendNext()).isFalse(); // waiting for its next attempt
        for (int attempt = 2; attempt <= 8; attempt++) {
            db.sql("UPDATE outbox_message SET next_attempt_at = now() - interval '1 minute'").update();
            assertThat(notifications.sendNext()).isTrue();
        }
        assertThat(outbox.findAll()).extracting(OutboxMessage::getStatus).containsExactly(Status.FAILED);
    }

    @Test
    void severalWorkersSendEachMessageOnce() throws Exception {
        UUID fund = data.openFund(manager, "100");
        for (int i = 0; i < 20; i++) {
            data.readyToAccept(investor, fund, "5");
        }
        Race.run(Collections.nCopies(5, () -> {
            while (notifications.sendNext()) {
                // keep going
            }
            return "DONE";
        }));
        verify(mailSender, times(20)).send(any(MimeMessagePreparator.class));
    }
}
