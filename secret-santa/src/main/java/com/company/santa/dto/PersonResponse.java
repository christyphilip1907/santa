package com.company.santa.dto;

import com.company.santa.domain.Employee;
import com.company.santa.domain.WorkGroup;

public record PersonResponse(String empCode, String name, String email, WorkGroup group) {

    public static PersonResponse from(Employee e) {
        return new PersonResponse(e.getEmpCode(), e.getName(), e.getEmail(), e.getWorkGroup());
    }
}
