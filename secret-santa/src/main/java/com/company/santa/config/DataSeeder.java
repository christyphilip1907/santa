package com.company.santa.config;

import com.company.santa.domain.Employee;
import com.company.santa.domain.Role;
import com.company.santa.domain.WorkGroup;
import com.company.santa.repository.EmployeeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates (or refreshes) the admin login from ADMIN_CODE / ADMIN_PASSWORD at startup.
 * A newly seeded admin is not part of the draw (participant=false).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements ApplicationRunner {

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;
    private final SantaProperties properties;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        SantaProperties.Admin admin = properties.admin();
        String code = admin.code().trim();
        employeeRepository.findByEmpCode(code).ifPresentOrElse(existing -> {
            existing.setRole(Role.ADMIN);
            if (existing.getPasswordHash() == null || !passwordEncoder.matches(admin.password(), existing.getPasswordHash())) {
                existing.setPasswordHash(passwordEncoder.encode(admin.password()));
                log.info("Admin '{}' password refreshed from configuration", code);
            }
        }, () -> {
            employeeRepository.save(Employee.builder()
                    .empCode(code)
                    .name(admin.name())
                    .email(admin.email())
                    .role(Role.ADMIN)
                    .workGroup(WorkGroup.OFFICE)
                    .participant(false)
                    .passwordHash(passwordEncoder.encode(admin.password()))
                    .build());
            log.info("Seeded admin '{}'", code);
        });
    }
}
