package com.fundflow.notification;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * Turns a message into the two versions of an e-mail: HTML, and plain text for programs that do not
 * show HTML. The outbox stores only the plain message, so a new design also applies to waiting e-mails.
 */
@Component
class EmailTemplate {

    private static final String PARAGRAPH = "<p style=\"margin:0 0 12px;\">%s</p>";
    private static final String CODE = """
            <p style="margin:20px 0; padding:16px; background:#eef4fd; border-radius:6px; text-align:center; \
            font-family:'Courier New', monospace; font-size:32px; font-weight:bold; letter-spacing:8px; color:#1d5fd0;">%s</p>""";
    private static final String BUTTON = """
            <p style="margin:24px 0 0;"><a href="%s" style="display:inline-block; padding:11px 20px; background:#1d5fd0; \
            border-radius:4px; color:#ffffff; font-weight:bold; text-decoration:none;">Open in FundFlow</a></p>""";

    private final String layout;
    private final String appUrl;

    EmailTemplate(@Value("classpath:email/layout.html") Resource layout, @Value("${fundflow.app-url}") String appUrl) {
        try {
            this.layout = layout.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        this.appUrl = appUrl;
    }

    String html(OutboxMessage message) {
        String content = message.getBody().lines()
                .filter(line -> !line.isBlank())
                .map(EmailTemplate::line)
                .collect(Collectors.joining("\n"));
        if (message.getPath() != null) {
            content += BUTTON.formatted(HtmlUtils.htmlEscape(appUrl + message.getPath()));
        }
        return layout.replace("{{title}}", HtmlUtils.htmlEscape(message.getSubject())).replace("{{content}}", content);
    }

    String text(OutboxMessage message) {
        return message.getPath() == null ? message.getBody() : message.getBody() + "\n\n" + appUrl + message.getPath();
    }

    /** Escaped, because fund names and reasons are typed by users. A line with only a 6-digit code stands out. */
    private static String line(String line) {
        return (line.matches("\\d{6}") ? CODE : PARAGRAPH).formatted(HtmlUtils.htmlEscape(line));
    }
}
