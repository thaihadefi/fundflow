package com.fundflow.notification;

import com.fundflow.common.WorkflowEvent;
import com.fundflow.security.AppUser;
import com.fundflow.security.AppUserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.mail.javamail.MimeMessagePreparator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional outbox. An e-mail cannot be rolled back, so it is never sent during a business
 * transaction: a row is saved with the business change, and sent after that change has committed.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final OutboxRepository outbox;
    private final AppUserRepository users;
    private final JavaMailSender mailSender;
    private final EmailTemplate template;
    private final String from;

    public NotificationService(OutboxRepository outbox, AppUserRepository users, JavaMailSender mailSender,
            EmailTemplate template, @Value("${fundflow.mail-from}") String from) {
        this.outbox = outbox;
        this.users = users;
        this.mailSender = mailSender;
        this.template = template;
        this.from = from;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(WorkflowEvent event) {
        if (event.notice() != null) {
            outbox.save(new OutboxMessage(event.notice(), pageOf(event)));
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void queuePasswordReset(UUID recipient, String body) {
        outbox.save(new OutboxMessage(new WorkflowEvent.Notice(recipient, OutboxMessage.PASSWORD_RESET, body), null));
    }

    /** Where the investor can see what the e-mail is about. */
    private static String pageOf(WorkflowEvent event) {
        return switch (event.subject()) {
            case INVESTOR -> "/profile";
            case SUBSCRIPTION -> "/subscriptions/" + event.subjectId();
        };
    }

    /**
     * Sends one message. The row stays locked while sending; if the application dies, the lock is
     * released and the message is tried again. So delivery is at least once: a crash after sending
     * but before the commit sends the same e-mail twice.
     *
     * @return false when there is nothing to send
     */
    @Transactional
    public boolean sendNext() {
        Optional<OutboxMessage> next = outbox.lockNext(Instant.now());
        if (next.isEmpty()) {
            return false;
        }
        OutboxMessage message = next.get();
        if (message.resetExpiredAt(Instant.now())) {
            message.markFailed();
            return true;
        }
        AppUser recipient = users.findById(message.getRecipientId()).orElseThrow();
        MimeMessagePreparator mail = mime -> {
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8"); // true: text and HTML versions
            helper.setFrom(from, "FundFlow");
            helper.setTo(recipient.getEmail());
            helper.setSubject(message.getSubject());
            helper.setText(template.text(message), template.html(message));
        };
        try {
            mailSender.send(mail);
            message.markSent();
        } catch (MailException e) {
            message.markAttemptFailed();
            log.warn("Outbox message {} not sent, attempt {}: {}", message.getId(), message.getAttempts(), e.getMessage());
        }
        return true;
    }
}
