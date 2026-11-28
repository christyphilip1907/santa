package com.company.santa.web;

import com.company.santa.domain.Assignment;
import com.company.santa.domain.Employee;
import com.company.santa.domain.Event;
import com.company.santa.domain.EventStatus;
import com.company.santa.domain.MsgStatus;
import com.company.santa.domain.Role;
import com.company.santa.domain.WorkGroup;
import com.company.santa.repository.AssignmentRepository;
import com.company.santa.repository.EmployeeRepository;
import com.company.santa.repository.EventRepository;
import com.company.santa.repository.GiftDelegationRepository;
import com.company.santa.repository.WishlistRepository;
import com.company.santa.service.DrawExportService;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventHistoryTest {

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

    private Employee emp1;
    private Employee emp2;

    @BeforeEach
    void setUp() {
        clean();
        emp1 = employee("EMP1", "Zoe One");
        emp2 = employee("EMP2", "Adam Two");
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

    private Employee employee(String code, String name) {
        return employeeRepository.save(Employee.builder().empCode(code).name(name)
                .email(code.toLowerCase() + "@company.com").role(Role.EMPLOYEE).workGroup(WorkGroup.OFFICE)
                .participant(true).build());
    }

    private Event event(String name, EventStatus status) {
        Event event = eventRepository.save(Event.builder().name(name).status(status).createdAt(Instant.now()).build());
        assignmentRepository.save(Assignment.builder().event(event).giver(emp1).receiver(emp2)
                .msgStatus(MsgStatus.SENT).build());
        assignmentRepository.save(Assignment.builder().event(event).giver(emp2).receiver(emp1)
                .msgStatus(MsgStatus.SENT).build());
        return event;
    }

    private String adminToken() throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empCode\":\"admin\",\"password\":\"admin-password\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("token").asString();
    }

    @Test
    void listsAllEventsNewestFirstAndLoadsOldOnes() throws Exception {
        String admin = adminToken();
        mvc.perform(get("/api/admin/events").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        Event old = event("Secret Santa 2025", EventStatus.CONFIRMED);
        event("Secret Santa 2026", EventStatus.DRAFT);

        mvc.perform(get("/api/admin/events").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Secret Santa 2026"))
                .andExpect(jsonPath("$[0].status").value("DRAFT"))
                .andExpect(jsonPath("$[1].name").value("Secret Santa 2025"))
                .andExpect(jsonPath("$[1].participants").value(2));

        mvc.perform(get("/api/admin/events/" + old.getId()).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Secret Santa 2025"))
                .andExpect(jsonPath("$.assignments.length()").value(2));

        mvc.perform(get("/api/admin/events/999999").header("Authorization", admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void eventListIsAdminOnly() throws Exception {
        mvc.perform(get("/api/admin/events"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void resendIsOnlyAllowedForTheLatestEvent() throws Exception {
        String admin = adminToken();
        Event old = event("Secret Santa 2025", EventStatus.CONFIRMED);
        event("Secret Santa 2026", EventStatus.CONFIRMED);
        Long oldAssignmentId = assignmentRepository.findDetailedByEventId(old.getId()).get(0).getId();

        mvc.perform(post("/api/admin/assignments/" + oldAssignmentId + "/resend").header("Authorization", admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("E-mails can only be resent for the latest event."));
    }

    @Test
    void exportsTheDrawAsExcelWithChecks() throws Exception {
        String admin = adminToken();
        Event draft = event("Secret Santa 2026", EventStatus.DRAFT);

        byte[] file = mvc.perform(get("/api/admin/events/" + draft.getId() + "/export").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", DrawExportService.CONTENT_TYPE))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("Secret-Santa-2026-draw.xlsx")))
                .andReturn().getResponse().getContentAsByteArray();

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            Sheet draw = wb.getSheet("Draw");
            assertThat(draw.getLastRowNum()).isEqualTo(2);
            assertThat(draw.getRow(0).getCell(2).getStringCellValue()).isEqualTo("Giver name");
            assertThat(draw.getRow(1).getCell(9).getStringCellValue()).isEqualTo("OK");
            Sheet checks = wb.getSheet("Checks");
            assertThat(checks.getRow(checks.getLastRowNum()).getCell(1).getStringCellValue())
                    .isEqualTo("All checks passed");
        }
    }

    @Test
    void exportReportsProblemsAndRejectsEventsWithoutDraw() throws Exception {
        String admin = adminToken();
        Event empty = eventRepository.save(Event.builder().name("Empty").status(EventStatus.DRAFT)
                .createdAt(Instant.now()).build());
        mvc.perform(get("/api/admin/events/" + empty.getId() + "/export").header("Authorization", admin))
                .andExpect(status().isConflict());

        employeeRepository.save(Employee.builder().empCode("EMP3").name("Not Drawn")
                .email("emp3@company.com").role(Role.EMPLOYEE).workGroup(WorkGroup.REMOTE).participant(true).build());

        Event draft = event("Secret Santa 2026", EventStatus.DRAFT);
        byte[] xlsx = mvc.perform(get("/api/admin/events/" + draft.getId() + "/export").header("Authorization", admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet checks = wb.getSheet("Checks");
            assertThat(checks.getRow(checks.getLastRowNum()).getCell(1).getStringCellValue())
                    .startsWith("Problems found");
            boolean missingReported = false;
            for (var row : checks) {
                var cell = row.getCell(2);
                if (cell != null && cell.getStringCellValue().contains("Not Drawn (EMP3)")) {
                    missingReported = true;
                }
            }
            assertThat(missingReported).isTrue();
        }

        mvc.perform(get("/api/admin/events/" + draft.getId() + "/export"))
                .andExpect(status().isUnauthorized());
    }
}
