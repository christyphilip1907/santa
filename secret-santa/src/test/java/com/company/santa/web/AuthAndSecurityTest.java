package com.company.santa.web;

import com.company.santa.domain.Employee;
import com.company.santa.domain.Role;
import com.company.santa.domain.WorkGroup;
import com.company.santa.repository.AssignmentRepository;
import com.company.santa.repository.EmployeeRepository;
import com.company.santa.repository.EventRepository;
import com.company.santa.repository.GiftDelegationRepository;
import com.company.santa.repository.WishlistRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndSecurityTest {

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

    @BeforeEach
    void setUp() {
        delegationRepository.deleteAll();
        wishlistRepository.deleteAll();
        assignmentRepository.deleteAll();
        eventRepository.deleteAll();
        employeeRepository.findAll().stream()
                .filter(e -> !e.getEmpCode().equals("admin"))
                .forEach(employeeRepository::delete);
        employeeRepository.save(Employee.builder().empCode("EMP1").name("Emp One").email("emp1@company.com")
                .role(Role.EMPLOYEE).workGroup(WorkGroup.OFFICE).participant(true)
                .passwordHash(passwordEncoder.encode("emp-pass1")).build());
        employeeRepository.save(Employee.builder().empCode("EMP2").name("Emp Two").email("emp2@company.com")
                .role(Role.EMPLOYEE).workGroup(WorkGroup.OFFICE).participant(true).build());
    }

    private String login(String code, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empCode\":\"" + code + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(body);
        return json.get("token").asString();
    }

    @Test
    void seededAdminCanLogIn() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empCode\":\"admin\",\"password\":\"admin-password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.user.empCode").value("admin"));
    }

    @Test
    void employeeIdIsNotCaseSensitiveAtLogin() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empCode\":\"emp1\",\"password\":\"emp-pass1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.empCode").value("EMP1"));
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empCode\":\"admin\",\"password\":\"nope-nope\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid employee ID or password."));
    }

    @Test
    void employeeWithoutPasswordCannotLogIn() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"empCode\":\"EMP2\",\"password\":\"anything\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void missingFieldsReturnValidationMessage() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void mailStatusAndTestMailAreAdminOnly() throws Exception {
        String admin = "Bearer " + login("admin", "admin-password");
        String employee = "Bearer " + login("EMP1", "emp-pass1");

        mvc.perform(get("/api/admin/mail").header("Authorization", employee))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/mail").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.from").value("santa@test.local"))
                .andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(post("/api/admin/mail/test").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"to\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/mail/test").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"to\":\"me@company.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("MAIL_ENABLED=false")));
    }

    @Test
    void adminEndpointsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/admin/event"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(get("/api/admin/event").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void employeeCannotAccessAdminEndpoints() throws Exception {
        String token = login("EMP1", "emp-pass1");
        mvc.perform(get("/api/admin/event").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(post("/api/admin/event/generate").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/me/wishlist").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.open").value(false));
    }

    @Test
    void adminCanAccessAdminEndpointsAndConfirmOnlyOnce() throws Exception {
        String token = login("admin", "admin-password");
        mvc.perform(get("/api/admin/event").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/admin/event/generate").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.assignments.length()").value(2));
        mvc.perform(post("/api/admin/event/confirm-send").header("Authorization", "Bearer " + token))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        mvc.perform(post("/api/admin/event/confirm-send").header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void meEndpointsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/me/receiver")).andExpect(status().isUnauthorized());
    }
}
