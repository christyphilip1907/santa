package com.company.santa.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "employee")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Employee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "emp_code", nullable = false, unique = true, length = 50)
    private String empCode;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 254)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Role role = Role.EMPLOYEE;

    @Enumerated(EnumType.STRING)
    @Column(name = "work_group", nullable = false, length = 20)
    @Builder.Default
    private WorkGroup workGroup = WorkGroup.OFFICE;

    @Column(nullable = false)
    private boolean participant;

    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @OneToMany(mappedBy = "giver")
    @Builder.Default
    private List<Assignment> givenAssignments = new ArrayList<>();

    @OneToMany(mappedBy = "receiver")
    @Builder.Default
    private List<Assignment> receivedAssignments = new ArrayList<>();

    @OneToMany(mappedBy = "employee")
    @Builder.Default
    private List<WishlistItem> wishlistItems = new ArrayList<>();
}
