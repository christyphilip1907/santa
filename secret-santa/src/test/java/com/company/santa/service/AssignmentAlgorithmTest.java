package com.company.santa.service;

import com.company.santa.domain.Employee;
import com.company.santa.domain.WorkGroup;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AssignmentAlgorithmTest {

    private final Random random = new SecureRandom();

    private static List<Employee> people(int office, int remote) {
        List<Employee> list = new ArrayList<>();
        long id = 1;
        for (int i = 0; i < office; i++, id++) {
            list.add(Employee.builder().id(id).empCode("O" + id).name("Office " + id).email("o" + id + "@x.com")
                    .workGroup(WorkGroup.OFFICE).participant(true).build());
        }
        for (int i = 0; i < remote; i++, id++) {
            list.add(Employee.builder().id(id).empCode("R" + id).name("Remote " + id).email("r" + id + "@x.com")
                    .workGroup(WorkGroup.REMOTE).participant(true).build());
        }
        return list;
    }

    @RepeatedTest(50)
    void nobodyGetsThemselves() {
        List<AssignmentService.Pairing> pairs = AssignmentService.createPairs(people(120, 30), random);
        assertThat(pairs).allSatisfy(p -> assertThat(p.giver().getId()).isNotEqualTo(p.receiver().getId()));
    }

    @RepeatedTest(50)
    void everyoneGivesAndReceivesExactlyOnce() {
        List<Employee> participants = people(97, 53);
        List<AssignmentService.Pairing> pairs = AssignmentService.createPairs(participants, random);

        Set<Long> all = new HashSet<>();
        participants.forEach(e -> all.add(e.getId()));
        Set<Long> givers = new HashSet<>();
        Set<Long> receivers = new HashSet<>();
        pairs.forEach(p -> {
            assertThat(givers.add(p.giver().getId())).as("giver appears once").isTrue();
            assertThat(receivers.add(p.receiver().getId())).as("receiver appears once").isTrue();
        });
        assertThat(pairs).hasSize(participants.size());
        assertThat(givers).isEqualTo(all);
        assertThat(receivers).isEqualTo(all);
    }

    @RepeatedTest(50)
    void groupsAreNeverMixed() {
        List<AssignmentService.Pairing> pairs = AssignmentService.createPairs(people(10, 7), random);
        assertThat(pairs).allSatisfy(p ->
                assertThat(p.giver().getWorkGroup()).isEqualTo(p.receiver().getWorkGroup()));
    }

    @Test
    void twoPeopleGiveToEachOther() {
        List<AssignmentService.Pairing> pairs = AssignmentService.createPairs(people(2, 0), random);
        assertThat(pairs).hasSize(2);
        assertThat(pairs.get(0).receiver()).isSameAs(pairs.get(1).giver());
        assertThat(pairs.get(1).receiver()).isSameAs(pairs.get(0).giver());
    }

    @Test
    void groupOfOneIsRejected() {
        assertThatThrownBy(() -> AssignmentService.createPairs(people(5, 1), random))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("REMOTE")
                .hasMessageContaining("at least 2");
    }

    @Test
    void fewerThanTwoParticipantsIsRejected() {
        assertThatThrownBy(() -> AssignmentService.createPairs(people(1, 0), random))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> AssignmentService.createPairs(List.of(), random))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void temporaryPasswordsHaveNoAmbiguousCharacters() {
        PasswordGenerator generator = new PasswordGenerator();
        for (int i = 0; i < 500; i++) {
            String password = generator.generate();
            assertThat(password).hasSize(8).doesNotContainAnyWhitespaces();
            assertThat(password).doesNotContain("0", "O", "1", "l", "I");
        }
    }
}
