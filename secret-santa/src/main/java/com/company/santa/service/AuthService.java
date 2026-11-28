package com.company.santa.service;

import com.company.santa.domain.Employee;
import com.company.santa.dto.LoginRequest;
import com.company.santa.dto.LoginResponse;
import com.company.santa.dto.UserResponse;
import com.company.santa.repository.EmployeeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String INVALID_LOGIN = "Invalid employee ID or password.";

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String code = request.empCode().trim();
        // Exact match first; otherwise ignore case ("e1001" logs in as "E1001") if that is unambiguous.
        Optional<Employee> found = employeeRepository.findByEmpCode(code).or(() -> {
            List<Employee> matches = employeeRepository.findByEmpCodeIgnoreCase(code);
            return matches.size() == 1 ? Optional.of(matches.get(0)) : Optional.empty();
        });
        String hash = found.map(Employee::getPasswordHash).orElse(null);
        if (hash == null || !passwordEncoder.matches(request.password(), hash)) {
            throw new UnauthorizedException(INVALID_LOGIN);
        }
        Employee employee = found.get();
        JwtService.IssuedToken token = jwtService.issue(employee);
        return new LoginResponse(token.token(), token.expiresAt(), UserResponse.from(employee));
    }
}
