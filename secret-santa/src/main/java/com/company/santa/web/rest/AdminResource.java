package com.company.santa.web.rest;

import com.company.santa.dto.AdminDelegationsResponse;
import com.company.santa.dto.AssignmentResponse;
import com.company.santa.dto.CreateEventRequest;
import com.company.santa.dto.EventResponse;
import com.company.santa.dto.EventSummary;
import com.company.santa.dto.MailStatusResponse;
import com.company.santa.dto.TestMailRequest;
import com.company.santa.dto.UploadSummary;
import com.company.santa.dto.WishlistUploadSummary;
import com.company.santa.service.AssignmentService;
import com.company.santa.service.DelegationService;
import com.company.santa.service.DrawExportService;
import com.company.santa.service.EventService;
import com.company.santa.service.MailService;
import com.company.santa.service.MessageService;
import com.company.santa.service.UploadService;
import com.company.santa.service.WishlistUploadService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminResource {

    private final UploadService uploadService;
    private final EventService eventService;
    private final AssignmentService assignmentService;
    private final MessageService messageService;
    private final WishlistUploadService wishlistUploadService;
    private final MailService mailService;
    private final DelegationService delegationService;
    private final DrawExportService drawExportService;

    @PostMapping(path = "/employees/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadSummary upload(@RequestParam("file") MultipartFile file) {
        return uploadService.upload(file);
    }

    @PostMapping(path = "/wishlist/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public WishlistUploadSummary uploadWishlist(@RequestParam("file") MultipartFile file) {
        return wishlistUploadService.upload(file);
    }

    @PostMapping("/event")
    public ResponseEntity<EventResponse> createEvent(@Valid @RequestBody(required = false) CreateEventRequest request) {
        EventResponse event = eventService.createDraft(request == null ? null : request.name());
        return ResponseEntity.status(HttpStatus.CREATED).body(event);
    }

    @PostMapping("/event/generate")
    public EventResponse generate() {
        return assignmentService.generate();
    }

    /**
     * Latest event with its assignments, or 204 when no event exists yet.
     */
    @GetMapping("/event")
    public ResponseEntity<EventResponse> latestEvent() {
        return eventService.latest()
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /**
     * All events, newest first (for the event selector on the status page).
     */
    @GetMapping("/events")
    public List<EventSummary> events() {
        return eventService.all();
    }

    /**
     * One event with its assignments (404 when it does not exist).
     */
    @GetMapping("/events/{id}")
    public EventResponse event(@PathVariable Long id) {
        return eventService.toResponse(id);
    }

    /**
     * Excel file of the draw (sheets "Draw" and "Checks") to verify it before sending. 409 when there is no draw.
     */
    @GetMapping("/events/{id}/export")
    public ResponseEntity<byte[]> exportDraw(@PathVariable Long id) {
        DrawExportService.ExportFile file = drawExportService.export(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(DrawExportService.CONTENT_TYPE))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .body(file.content());
    }

    @PostMapping("/event/confirm-send")
    public ResponseEntity<EventResponse> confirmAndSend() {
        mailService.verifyConnection();
        Long eventId = assignmentService.confirm();
        messageService.sendAllAsync(eventId);
        return ResponseEntity.accepted().body(eventService.toResponse(eventId));
    }

    @GetMapping("/mail")
    public MailStatusResponse mailStatus() {
        return mailService.status();
    }

    @PostMapping("/mail/test")
    public ResponseEntity<Void> sendTestMail(@Valid @RequestBody TestMailRequest request) {
        mailService.sendTest(request.to().trim());
        return ResponseEntity.noContent().build();
    }

    /**
     * Gift collection delegations of the latest event, or 204 when no event exists yet.
     */
    @GetMapping("/delegations")
    public ResponseEntity<AdminDelegationsResponse> delegations() {
        return delegationService.adminList()
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/assignments/{id}/resend")
    public ResponseEntity<AssignmentResponse> resend(@PathVariable Long id) {
        AssignmentResponse assignment = messageService.prepareResend(id);
        messageService.resendAsync(id);
        return ResponseEntity.accepted().body(assignment);
    }
}
