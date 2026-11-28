package com.company.santa.dto;

import com.company.santa.domain.Employee;

/**
 * A colleague that can be picked as delegate. Deliberately without e-mail address.
 */
public record DelegateOption(Long id, String empCode, String name) {

    public static DelegateOption from(Employee e) {
        return new DelegateOption(e.getId(), e.getEmpCode(), e.getName());
    }
}
