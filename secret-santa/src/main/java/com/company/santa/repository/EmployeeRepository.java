package com.company.santa.repository;

import com.company.santa.domain.Employee;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    Optional<Employee> findByEmpCode(String empCode);

    List<Employee> findByEmpCodeIgnoreCase(String empCode);

    List<Employee> findByParticipantTrueOrderByIdAsc();
}
