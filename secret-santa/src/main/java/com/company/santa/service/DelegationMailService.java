package com.company.santa.service;

import com.company.santa.config.AsyncConfig;
import com.company.santa.config.SantaProperties;
import com.company.santa.domain.Employee;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;

/**
 * E-mails about gift collection delegations. Sent asynchronously and only after the change was committed,
 * so a slow or broken mail server never blocks or rolls back saving a delegation.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DelegationMailService {

    private final MailService mailService;
    private final SantaProperties properties;

    public record Person(String empCode, String name, String email) {
        static Person of(Employee e) {
            return e == null ? null : new Person(e.getEmpCode(), e.getName(), e.getEmail());
        }
    }

    /**
     * Published by {@link DelegationService}. {@code delegate} is null when the delegation was removed,
     * {@code previousDelegate} is null when there was none or it is the same person.
     */
    public record DelegationChanged(String eventName, Person employee, Person delegate, Person previousDelegate,
                                    String note) {
    }

    @Async(AsyncConfig.MAIL_EXECUTOR)
    @TransactionalEventListener
    public void onDelegationChanged(DelegationChanged change) {
        Person employee = change.employee();
        Person delegate = change.delegate();
        Person previous = change.previousDelegate();
        String event = change.eventName();

        if (delegate != null) {
            send(delegate.email(), "Please collect a Secret Santa gift for " + employee.name(),
                    page(event, "Hi " + esc(delegate.name()) + ",",
                            "<p><strong>" + esc(employee.name()) + "</strong> (" + esc(employee.empCode())
                                    + ") will not be available and has asked you to <strong>collect their Secret Santa"
                                    + " gift</strong> for " + esc(event) + ".</p>"
                                    + noteBlock(change.note())
                                    + "<p>Please collect the gift on their behalf and hand it over to them later."
                                    + " Thank you!</p>"));
            send(employee.email(), "Your gift will be collected by " + delegate.name(),
                    page(event, "Hi " + esc(employee.name()) + ",",
                            "<p>You asked <strong>" + esc(delegate.name()) + "</strong> (" + esc(delegate.empCode())
                                    + ") to collect your Secret Santa gift. We have e-mailed them.</p>"
                                    + noteBlock(change.note())
                                    + "<p>You can change or remove this on the <strong>Delegation</strong> page: "
                                    + link() + "</p>"));
        }
        if (previous != null) {
            send(previous.email(), "No longer needed: collecting " + employee.name() + "'s gift",
                    page(event, "Hi " + esc(previous.name()) + ",",
                            "<p><strong>" + esc(employee.name()) + "</strong> no longer needs you to collect their"
                                    + " Secret Santa gift for " + esc(event) + ". Nothing to do for you.</p>"));
        }
        if (delegate == null) {
            send(employee.email(), "Your gift collection delegation was removed",
                    page(event, "Hi " + esc(employee.name()) + ",",
                            "<p>Your gift collection delegation was removed, so you will collect your Secret Santa"
                                    + " gift yourself.</p><p>You can add a new one on the <strong>Delegation</strong>"
                                    + " page: " + link() + "</p>"));
        }
    }

    private void send(String to, String subject, String html) {
        try {
            mailService.sendHtml(to, subject, html);
        } catch (Exception ex) {
            log.warn("Delegation e-mail to {} failed: {}", to, ex.getMessage());
        }
    }

    private String link() {
        String url = esc(properties.appUrl());
        return "<a href=\"" + url + "\">" + url + "</a>";
    }

    private static String noteBlock(String note) {
        if (note == null || note.isBlank()) {
            return "";
        }
        return "<p style=\"background: #f6f6f6; border-left: 3px solid #b3001b; padding: 8px 12px;\">"
                + "<strong>Note:</strong> " + esc(note).replace("\n", "<br>") + "</p>";
    }

    private static String page(String event, String greeting, String body) {
        return """
                <!DOCTYPE html>
                <html>
                <body style="font-family: Arial, Helvetica, sans-serif; color: #222; line-height: 1.5;">
                  <div style="max-width: 560px; margin: 0 auto; padding: 24px; border: 1px solid #eee; border-radius: 8px;">
                    <h2 style="color: #b3001b; margin-top: 0;">&#127873; %s</h2>
                    <p>%s</p>
                    %s
                  </div>
                </body>
                </html>
                """.formatted(esc(event), greeting, body);
    }

    private static String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }
}
