package com.company.santa.service;

import com.company.santa.domain.Employee;
import com.company.santa.domain.Event;
import com.company.santa.domain.EventStatus;
import com.company.santa.domain.Role;
import com.company.santa.domain.WishlistItem;
import com.company.santa.domain.WorkGroup;
import com.company.santa.dto.EventResponse;
import com.company.santa.dto.UploadSummary;
import com.company.santa.dto.WishlistItemRequest;
import com.company.santa.repository.AssignmentRepository;
import com.company.santa.repository.EmployeeRepository;
import com.company.santa.repository.EventRepository;
import com.company.santa.repository.GiftDelegationRepository;
import com.company.santa.repository.WishlistRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class DrawServiceIntegrationTest {

    @Autowired
    private AssignmentService assignmentService;
    @Autowired
    private UploadService uploadService;
    @Autowired
    private WishlistService wishlistService;
    @Autowired
    private EventService eventService;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private EventRepository eventRepository;
    @Autowired
    private AssignmentRepository assignmentRepository;
    @Autowired
    private WishlistRepository wishlistRepository;
    @Autowired
    private GiftDelegationRepository delegationRepository;

    @BeforeEach
    void clean() {
        delegationRepository.deleteAll();
        wishlistRepository.deleteAll();
        assignmentRepository.deleteAll();
        eventRepository.deleteAll();
        employeeRepository.findAll().stream()
                .filter(e -> !e.getEmpCode().equals("admin"))
                .forEach(employeeRepository::delete);
    }

    private Employee employee(String code, WorkGroup group) {
        return employeeRepository.save(Employee.builder().empCode(code).name("Name " + code)
                .email(code.toLowerCase() + "@company.com").role(Role.EMPLOYEE).workGroup(group)
                .participant(true).build());
    }

    @Test
    void regeneratingDraftDrawKeepsWishlistItems() {
        Employee a = employee("E1", WorkGroup.OFFICE);
        Employee b = employee("E2", WorkGroup.OFFICE);
        employee("E3", WorkGroup.OFFICE);
        employee("E4", WorkGroup.REMOTE);
        employee("E5", WorkGroup.REMOTE);

        eventService.createDraft("Xmas test");
        wishlistService.create(a.getId(), new WishlistItemRequest("Book", "https://example.com/book", null, List.of("Bags"), null));
        wishlistService.create(b.getId(), new WishlistItemRequest("Mug", null, "Blue please", null, null));

        EventResponse first = assignmentService.generate();
        assertThat(first.assignments()).hasSize(5);
        assertThat(wishlistRepository.count()).isEqualTo(2);

        for (int i = 0; i < 5; i++) {
            EventResponse again = assignmentService.generate();
            assertThat(again.id()).isEqualTo(first.id());
            assertThat(again.assignments()).hasSize(5);
            assertThat(assignmentRepository.countByEventId(first.id())).isEqualTo(5);
        }
        assertThat(wishlistRepository.count()).isEqualTo(2);
        assertThat(wishlistRepository.findByEventIdAndEmployeeId(first.id(), a.getId()))
                .extracting(WishlistItem::getPreference1).containsExactly("Book");
    }

    @Test
    void generateCreatesDraftEventWhenNoneExistsAndConfirmLocksIt() {
        employee("E1", WorkGroup.OFFICE);
        employee("E2", WorkGroup.OFFICE);

        EventResponse draft = assignmentService.generate();
        assertThat(draft.status()).isEqualTo(EventStatus.DRAFT);

        Long confirmedId = assignmentService.confirm();
        assertThat(confirmedId).isEqualTo(draft.id());
        assertThat(eventRepository.findById(draft.id())).get().extracting(Event::getStatus)
                .isEqualTo(EventStatus.CONFIRMED);
        assertThatThrownBy(() -> assignmentService.confirm()).isInstanceOf(ConflictException.class);

        EventResponse next = assignmentService.generate();
        assertThat(next.id()).isNotEqualTo(draft.id());
        assertThat(assignmentRepository.countByEventId(draft.id())).isEqualTo(2);
    }

    @Test
    void onlyOneDraftEventAtATime() {
        eventService.createDraft("One");
        assertThatThrownBy(() -> eventService.createDraft("Two")).isInstanceOf(ConflictException.class);
    }

    @Test
    void uploadCreatesUpdatesValidatesAndDeactivates() {
        Employee old = employee("OLD", WorkGroup.OFFICE);
        employee("E1", WorkGroup.OFFICE);
        String csv = "\uFEFFempCode,name,email,group,role\n"
                + "E1,Alice Updated,alice@company.com,REMOTE,\n"
                + "E2,Bob,bob@company.com,,ADMIN\n"
                + "E3,Carol,not-an-email,OFFICE,EMPLOYEE\n"
                + "E4,Dan,dan@company.com,MOON,\n"
                + "E2,Bob Again,bob2@company.com,OFFICE,\n"
                + ",NoCode,nocode@company.com,OFFICE,\n";
        UploadSummary summary = uploadService.upload(new MockMultipartFile("file", "e.csv", "text/csv",
                csv.getBytes(StandardCharsets.UTF_8)));

        assertThat(summary.totalRows()).isEqualTo(6);
        assertThat(summary.created()).isEqualTo(1);
        assertThat(summary.updated()).isEqualTo(1);
        assertThat(summary.deactivated()).isEqualTo(1);
        assertThat(summary.errors()).hasSize(4);
        assertThat(summary.errors().get(0).row()).isEqualTo(4);
        assertThat(summary.errors().get(0).message()).contains("email");
        assertThat(summary.errors().get(1).message()).contains("group");
        assertThat(summary.errors().get(2).message()).contains("duplicate");
        assertThat(summary.errors().get(3).message()).contains("empCode is required");

        Employee alice = employeeRepository.findByEmpCode("E1").orElseThrow();
        assertThat(alice.getName()).isEqualTo("Alice Updated");
        assertThat(alice.getWorkGroup()).isEqualTo(WorkGroup.REMOTE);
        assertThat(employeeRepository.findByEmpCode("E2").orElseThrow().getRole()).isEqualTo(Role.ADMIN);
        assertThat(employeeRepository.findById(old.getId()).orElseThrow().isParticipant()).isFalse();
        assertThat(employeeRepository.findByEmpCode("admin").orElseThrow().isParticipant()).isFalse();
    }

    @Test
    void uploadTreatsEmpCodesCaseInsensitivelyAndRejectsDuplicateEmails() {
        Employee existing = employee("E1", WorkGroup.OFFICE);
        String csv = "empCode,name,email,group,role\n"
                + "e1,Alice Lower,alice@company.com,OFFICE,\n"
                + "E2,Bob,bob@company.com,OFFICE,\n"
                + "e2,Bob Again,bob.other@company.com,OFFICE,\n"
                + "E3,Bob Twin,BOB@company.com,OFFICE,\n";
        UploadSummary summary = uploadService.upload(new MockMultipartFile("file", "e.csv", "text/csv",
                csv.getBytes(StandardCharsets.UTF_8)));

        assertThat(summary.created()).isEqualTo(1);
        assertThat(summary.updated()).isEqualTo(1);
        assertThat(summary.errors()).hasSize(2);
        assertThat(summary.errors().get(0).row()).isEqualTo(4);
        assertThat(summary.errors().get(0).message()).contains("duplicate empCode").contains("row 3");
        assertThat(summary.errors().get(1).row()).isEqualTo(5);
        assertThat(summary.errors().get(1).message()).contains("duplicate email").contains("row 3");

        // "e1" updated the existing "E1" instead of creating a second employee; the stored ID keeps its spelling.
        Employee alice = employeeRepository.findById(existing.getId()).orElseThrow();
        assertThat(alice.getEmpCode()).isEqualTo("E1");
        assertThat(alice.getName()).isEqualTo("Alice Lower");
        assertThat(employeeRepository.findByEmpCodeIgnoreCase("e1")).hasSize(1);
        assertThat(employeeRepository.findByEmpCodeIgnoreCase("E3")).isEmpty();
    }

    @Test
    void uploadWithoutRequiredHeaderIsRejected() {
        MockMultipartFile file = new MockMultipartFile("file", "e.csv", "text/csv",
                "code,name\nE1,Alice\n".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> uploadService.upload(file))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("empCode");
    }

    @Test
    void receiverIsHiddenUntilConfirmed() {
        Employee a = employee("E1", WorkGroup.OFFICE);
        Employee b = employee("E2", WorkGroup.OFFICE);
        assignmentService.generate();
        wishlistService.create(b.getId(), new WishlistItemRequest("Socks", null, null, null, null));

        assertThat(assignmentService.myReceiver(a.getId()).assigned()).isFalse();

        assignmentService.confirm();
        var receiver = assignmentService.myReceiver(a.getId());
        assertThat(receiver.assigned()).isTrue();
        assertThat(receiver.receiver().empCode()).isEqualTo("E2");
        assertThat(receiver.wishlist()).extracting("preference1").isEqualTo(List.of("Socks"));
    }
}
