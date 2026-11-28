package com.company.santa.service;

import com.company.santa.config.AsyncConfig;
import com.company.santa.config.SantaProperties;
import com.company.santa.domain.Assignment;
import com.company.santa.domain.EventStatus;
import com.company.santa.domain.MsgStatus;
import com.company.santa.dto.AssignmentResponse;
import com.company.santa.repository.AssignmentRepository;
import com.company.santa.repository.EventRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.HtmlUtils;

import java.time.Instant;
import java.util.List;

@Slf4j
@Service
public class MessageService {

    private static final int MAX_ERROR_LENGTH = 1000;

    private final AssignmentRepository assignmentRepository;
    private final EventRepository eventRepository;
    private final MailService mailService;
    private final PasswordGenerator passwordGenerator;
    private final PasswordEncoder passwordEncoder;
    private final SantaProperties properties;
    private final TransactionTemplate tx;

    public MessageService(AssignmentRepository assignmentRepository,
                          EventRepository eventRepository,
                          MailService mailService,
                          PasswordGenerator passwordGenerator,
                          PasswordEncoder passwordEncoder,
                          SantaProperties properties,
                          PlatformTransactionManager transactionManager) {
        this.assignmentRepository = assignmentRepository;
        this.eventRepository = eventRepository;
        this.mailService = mailService;
        this.passwordGenerator = passwordGenerator;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /**
     * Sends the e-mail to every giver of the event whose message is still PENDING, one after
     * another with a small delay so the SMTP server is not flooded.
     */
    @Async(AsyncConfig.MAIL_EXECUTOR)
    public void sendAllAsync(Long eventId) {
        List<Long> ids = assignmentRepository.findIdsByEventIdAndMsgStatus(eventId, MsgStatus.PENDING);
        log.info("Sending {} Secret Santa e-mails for event {}", ids.size(), eventId);
        for (int i = 0; i < ids.size(); i++) {
            deliver(ids.get(i));
            if (i < ids.size() - 1 && !pause()) {
                log.warn("E-mail delivery interrupted; remaining messages stay PENDING");
                return;
            }
        }
        log.info("Finished sending e-mails for event {}", eventId);
    }

    /**
     * Validates a resend request and marks the message PENDING. The actual delivery is triggered
     * separately via {@link #resendAsync(Long)} so validation errors reach the caller.
     */
    @Transactional
    public AssignmentResponse prepareResend(Long assignmentId) {
        Assignment assignment = assignmentRepository.findDetailedById(assignmentId)
                .orElseThrow(() -> new NotFoundException("Assignment not found."));
        if (assignment.getEvent().getStatus() != EventStatus.CONFIRMED) {
            throw new ConflictException("Messages can only be sent after the draw has been confirmed.");
        }
        Long latestId = eventRepository.findTopByOrderByIdDesc().map(e -> e.getId()).orElse(null);
        if (!assignment.getEvent().getId().equals(latestId)) {
            throw new ConflictException("E-mails can only be resent for the latest event.");
        }
        assignment.setMsgStatus(MsgStatus.PENDING);
        assignment.setError(null);
        return AssignmentResponse.from(assignment);
    }

    @Async(AsyncConfig.MAIL_EXECUTOR)
    public void resendAsync(Long assignmentId) {
        deliver(assignmentId);
    }

    private record Delivery(Long assignmentId, Long giverId, String giverCode, String giverName,
                            String giverEmail, String receiverName, String eventName) {
    }

    /**
     * Generates a fresh temporary password, sends the e-mail and only then stores the BCrypt hash,
     * so a failed e-mail never invalidates a password the giver already received.
     */
    void deliver(Long assignmentId) {
        try {
            Delivery d = tx.execute(status -> assignmentRepository.findDetailedById(assignmentId)
                    .map(a -> new Delivery(a.getId(), a.getGiver().getId(), a.getGiver().getEmpCode(),
                            a.getGiver().getName(), a.getGiver().getEmail(), a.getReceiver().getName(),
                            a.getEvent().getName()))
                    .orElse(null));
            if (d == null) {
                return;
            }
            String password = passwordGenerator.generate();
            mailService.sendHtml(d.giverEmail(), "Your Secret Santa match - " + d.eventName(), buildEmail(d, password));
            String hash = passwordEncoder.encode(password);
            tx.executeWithoutResult(status -> assignmentRepository.findDetailedById(assignmentId).ifPresent(a -> {
                a.getGiver().setPasswordHash(hash);
                a.setMsgStatus(MsgStatus.SENT);
                a.setMsgSentAt(Instant.now());
                a.setError(null);
            }));
        } catch (Exception ex) {
            log.warn("Sending e-mail for assignment {} failed: {}", assignmentId, ex.getMessage());
            markFailed(assignmentId, ex);
        }
    }

    private void markFailed(Long assignmentId, Exception ex) {
        String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        String error = message.length() > MAX_ERROR_LENGTH ? message.substring(0, MAX_ERROR_LENGTH) : message;
        try {
            tx.executeWithoutResult(status -> assignmentRepository.findById(assignmentId).ifPresent(a -> {
                a.setMsgStatus(MsgStatus.FAILED);
                a.setError(error);
            }));
        } catch (Exception inner) {
            log.error("Could not record failure for assignment {}", assignmentId, inner);
        }
    }

    private boolean pause() {
        long delay = properties.mail().delayMs();
        if (delay <= 0) {
            return true;
        }
        try {
            Thread.sleep(delay);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    String buildEmail(Delivery d, String password) {
        String giver = HtmlUtils.htmlEscape(d.giverName());
        String receiver = HtmlUtils.htmlEscape(d.receiverName());
        String code = HtmlUtils.htmlEscape(d.giverCode());
        String event = HtmlUtils.htmlEscape(d.eventName());
        String url = HtmlUtils.htmlEscape(properties.appUrl());
        return """
                <!DOCTYPE html>
                <html>
                <body style="font-family: Arial, Helvetica, sans-serif; color: #222; line-height: 1.5;">
                  <div style="max-width: 560px; margin: 0 auto; padding: 24px; border: 1px solid #eee; border-radius: 8px;">
                    <h2 style="color: #b3001b; margin-top: 0;">&#127877; %s</h2>
                    <p>Hi %s,</p>
                    <p>The draw is done! You are the Secret Santa for:</p>
                    <p style="font-size: 22px; font-weight: bold; color: #0b6e3b;">%s</p>
                    <p>Log in to see their wishlist and to add your own:</p>
                    <table style="border-collapse: collapse; margin: 12px 0;">
                      <tr><td style="padding: 4px 12px 4px 0;">App</td><td><a href="%s">%s</a></td></tr>
                      <tr><td style="padding: 4px 12px 4px 0;">Login ID</td><td><strong>%s</strong></td></tr>
                      <tr><td style="padding: 4px 12px 4px 0;">Temporary password</td>
                          <td><strong style="font-family: monospace; font-size: 16px;">%s</strong></td></tr>
                    </table>
                    <p style="color: #666; font-size: 13px;">Keep it a secret! This password replaces any password sent to you earlier.</p>
                  </div>
                </body>
                </html>
                """.formatted(event, giver, receiver, url, url, code, password);
    }
}
