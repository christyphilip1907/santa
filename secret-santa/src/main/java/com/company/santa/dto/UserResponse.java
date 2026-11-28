package com.company.santa.dto;

import com.company.santa.domain.Employee;
import com.company.santa.domain.Role;

public record UserResponse(Long id, String empCode, String name, Role role) {

    public static UserResponse from(Employee employee) {
        return new UserResponse(employee.getId(), employee.getEmpCode(), employee.getName(), employee.getRole());
    }
}
