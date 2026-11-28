package com.company.santa.web;

import com.company.santa.domain.Assignment;
import com.company.santa.domain.Employee;
import com.company.santa.domain.Event;
import com.company.santa.domain.MsgStatus;
import com.company.santa.domain.Role;
import com.company.santa.domain.WorkGroup;
import com.company.santa.repository.AssignmentRepository;
import com.company.santa.repository.EmployeeRepository;
import com.company.santa.repository.EventRepository;
import com.company.santa.repository.GiftDelegationRepository;
import com.company.santa.repository.WishlistRepository;
import com.company.santa.service.MailService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DelegationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper objectMapper;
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
    @Autowired
    private PasswordEncoder passwordEncoder;
    @MockitoSpyBean
    private MailService mailService;

    private Employee emp1;
    private Employee emp2;
    private Employee emp3;
    private Employee inactive;

    @BeforeEach
    void setUp() {
        clean();
        emp1 = employee("EMP1", "Zoe One", true, "emp-pass1");
        emp2 = employee("EMP2", "Adam Two", true, null);
        emp3 = employee("EMP3", "Mia Three", true, null);
        inactive = employee("EMP4", "Old Four", false, null);
    }

    @AfterEach
    void clean() {
        delegationRepository.deleteAll();
        wishlistRepository.deleteAll();
        assignmentRepository.deleteAll();
        eventRepository.deleteAll();
        employeeRepository.findAll().stream()
                .filter(e -> !e.getEmpCode().equals("admin"))
                .forEach(employeeRepository::delete);
    }

    private Employee employee(String code, String name, boolean participant, String password) {
        return employeeRepository.save(Employee.builder().empCode(code).name(name)
                .email(code.toLowerCase() + "@company.com").role(Role.EMPLOYEE).workGroup(WorkGroup.OFFICE)
                .participant(participant).passwordHash(password == null ? null : passwordEncoder.encode(password))
                .build());
    }

    private Event event() {
        return eventRepository.save(Event.builder().name("Xmas 2026").createdAt(Instant.now()).build());
    }

    private String login(String code, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empCode\":\"" + code + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("token").asString();
    }

    private static String body(Long delegateId, String note) {
        return "{\"delegateId\":" + delegateId + (note == null ? "" : ",\"note\":\"" + note + "\"") + "}";
    }

    @Test
    void delegationIsClosedUntilAnEventExists() throws Exception {
        String token = login("EMP1", "emp-pass1");
        mvc.perform(get("/api/me/delegation").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.open").value(false))
                .andExpect(jsonPath("$.canDelegate").value(false));
        mvc.perform(put("/api/me/delegation").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body(emp2.getId(), null)))
                .andExpect(status().isConflict());
    }

    @Test
    void candidatesAreOtherActiveParticipantsSortedByNameWithoutEmail() throws Exception {
        event();
        String token = login("EMP1", "emp-pass1");
        mvc.perform(get("/api/me/delegation/candidates").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Adam Two"))
                .andExpect(jsonPath("$[1].name").value("Mia Three"))
                .andExpect(jsonPath("$[0].email").doesNotExist());
    }

    @Test
    void employeeCanSetChangeAndRemoveTheirDelegation() throws Exception {
        event();
        String token = login("EMP1", "emp-pass1");

        mvc.perform(put("/api/me/delegation").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body(emp2.getId(), "On leave 22-24 Dec")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.delegate.name").value("Adam Two"))
                .andExpect(jsonPath("$.note").value("On leave 22-24 Dec"))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty());

        mvc.perform(put("/api/me/delegation").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body(emp3.getId(), "  ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.delegate.empCode").value("EMP3"))
                .andExpect(jsonPath("$.note").doesNotExist());
        assertThat(delegationRepository.count()).isEqualTo(1);

        mvc.perform(delete("/api/me/delegation").header("Authorization", token))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/me/delegation").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canDelegate").value(true))
                .andExpect(jsonPath("$.delegate").doesNotExist());
        assertThat(delegationRepository.count()).isZero();
    }

    @Test
    void invalidDelegatesAreRejected() throws Exception {
        event();
        String token = login("EMP1", "emp-pass1");
        mvc.perform(put("/api/me/delegation").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body(emp1.getId(), null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("yourself")));
        mvc.perform(put("/api/me/delegation").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body(inactive.getId(), null)))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/me/delegation").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body(999999L, null)))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/me/delegation").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        assertThat(delegationRepository.count()).isZero();
    }

    @Test
    void nonParticipantCannotDelegate() throws Exception {
        event();
        String admin = login("admin", "admin-password");
        mvc.perform(get("/api/me/delegation").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.open").value(true))
                .andExpect(jsonPath("$.canDelegate").value(false))
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(put("/api/me/delegation").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(body(emp2.getId(), null)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void onlyAdminsSeeAllDelegationsIncludingTheSecretSanta() throws Exception {
        String admin = login("admin", "admin-password");
        String employee = login("EMP1", "emp-pass1");

        mvc.perform(get("/api/admin/delegations").header("Authorization", admin))
                .andExpect(status().isNoContent());

        Event event = event();
        assignmentRepository.save(Assignment.builder().event(event).giver(emp3).receiver(emp1)
                .msgStatus(MsgStatus.PENDING).build());
        mvc.perform(put("/api/me/delegation").header("Authorization", employee)
                        .contentType(MediaType.APPLICATION_JSON).content(body(emp2.getId(), "Away")))
                .andExpect(status().isOk());

        mvc.perform(get("/api/admin/delegations").header("Authorization", employee))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/delegations"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/delegations").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventName").value("Xmas 2026"))
                .andExpect(jsonPath("$.delegations.length()").value(1))
                .andExpect(jsonPath("$.delegations[0].employeeName").value("Zoe One"))
                .andExpect(jsonPath("$.delegations[0].delegateName").value("Adam Two"))
                .andExpect(jsonPath("$.delegations[0].delegateEmail").value("emp2@company.com"))
                .andExpect(jsonPath("$.delegations[0].giverName").value("Mia Three"))
                .andExpect(jsonPath("$.delegations[0].note").value("Away"));
    }

    @Test
    void delegationChangesAreEmailedToTheColleaguesAndTheEmployee() throws Exception {
        event();
        String token = login("EMP1", "emp-pass1");

        mvc.perform(put("/api/me/delegation").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body(emp2.getId(), "On leave")))
                .andExpect(status().isOk());
        // Match on the note: background e-mails of the previous test may still arrive on the shared spy.
        verify(mailService, timeout(5000)).sendHtml(eq("emp2@company.com"),
                eq("Please collect a Secret Santa gift for Zoe One"), contains("On leave"));
        verify(mailService, timeout(5000)).sendHtml(eq("emp1@company.com"),
                eq("Your gift will be collected by Adam Two"), contains("On leave"));

        clearInvocations(mailService);
        mvc.perform(put("/api/me/delegation").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body(emp2.getId(), "On leave")))
                .andExpect(status().isOk());
        verify(mailService, after(500).never()).sendHtml(anyString(), anyString(), contains("On leave"));

        mvc.perform(put("/api/me/delegation").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body(emp3.getId(), null)))
                .andExpect(status().isOk());
        verify(mailService, timeout(5000)).sendHtml(eq("emp3@company.com"),
                eq("Please collect a Secret Santa gift for Zoe One"), anyString());
        verify(mailService, timeout(5000)).sendHtml(eq("emp2@company.com"),
                eq("No longer needed: collecting Zoe One's gift"), anyString());

        clearInvocations(mailService);
        mvc.perform(delete("/api/me/delegation").header("Authorization", token))
                .andExpect(status().isNoContent());
        verify(mailService, timeout(5000)).sendHtml(eq("emp3@company.com"),
                eq("No longer needed: collecting Zoe One's gift"), anyString());
        verify(mailService, timeout(5000)).sendHtml(eq("emp1@company.com"),
                eq("Your gift collection delegation was removed"), anyString());
    }
}
