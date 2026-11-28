package com.company.santa.service;

import com.company.santa.config.SantaProperties;
import com.company.santa.domain.Employee;
import com.company.santa.domain.EventStatus;
import com.company.santa.domain.Role;
import com.company.santa.domain.WorkGroup;
import com.company.santa.dto.RowError;
import com.company.santa.dto.UploadSummary;
import com.company.santa.repository.AssignmentRepository;
import com.company.santa.repository.EmployeeRepository;
import com.company.santa.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Imports the participant list from a CSV with the columns empCode,name,email,group,role.
 * The file is the full participant list: valid rows become participants, everyone else is
 * marked participant=false. Existing employees are matched by empCode and updated.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UploadService {

    static final String COL_EMP_CODE = "empCode";
    static final String COL_NAME = "name";
    static final String COL_EMAIL = "email";
    static final String COL_GROUP = "group";
    static final String COL_ROLE = "role";

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final EmployeeRepository employeeRepository;
    private final EventRepository eventRepository;
    private final AssignmentRepository assignmentRepository;
    private final SantaProperties properties;

    private record ValidRow(String empCode, String name, String email, WorkGroup group, Role role) {
    }

    @Transactional
    public UploadSummary upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Please choose a non-empty CSV file.");
        }
        String content = readContent(file);

        List<ValidRow> validRows = new ArrayList<>();
        List<RowError> errors = new ArrayList<>();
        int totalRows = 0;

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .get();
        try (CSVParser parser = CSVParser.builder().setReader(new StringReader(content)).setFormat(format).get()) {
            Map<String, Integer> headers = parser.getHeaderMap();
            List<String> missing = List.of(COL_EMP_CODE, COL_NAME, COL_EMAIL).stream()
                    .filter(h -> headers == null || !headers.containsKey(h))
                    .toList();
            if (!missing.isEmpty()) {
                throw new BadRequestException("The CSV is missing required column(s): " + String.join(", ", missing)
                        + ". Expected header: empCode,name,email,group,role");
            }

            Map<String, Long> firstRowByCode = new HashMap<>();
            Map<String, Long> firstRowByEmail = new HashMap<>();
            for (CSVRecord record : parser) {
                totalRows++;
                long row = parser.getCurrentLineNumber();
                String empCode = value(record, COL_EMP_CODE);
                String codeKey = codeKey(empCode);
                List<String> problems = new ArrayList<>();

                if (!record.isConsistent()) {
                    problems.add("wrong number of columns");
                }
                if (empCode.isEmpty()) {
                    problems.add("empCode is required");
                } else if (empCode.length() > 50) {
                    problems.add("empCode must be at most 50 characters");
                } else if (firstRowByCode.containsKey(codeKey)) {
                    problems.add("duplicate empCode (first seen on row " + firstRowByCode.get(codeKey)
                            + "; employee IDs are not case-sensitive)");
                }

                String name = value(record, COL_NAME);
                if (name.isEmpty()) {
                    problems.add("name is required");
                } else if (name.length() > 150) {
                    problems.add("name must be at most 150 characters");
                }

                String email = value(record, COL_EMAIL);
                String emailKey = email.toLowerCase(Locale.ROOT);
                if (email.isEmpty()) {
                    problems.add("email is required");
                } else if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
                    problems.add("email '" + email + "' is not a valid e-mail address");
                } else if (firstRowByEmail.containsKey(emailKey)) {
                    problems.add("duplicate email '" + email + "' (already used on row "
                            + firstRowByEmail.get(emailKey) + " by another empCode)");
                }

                WorkGroup group = parseEnum(value(record, COL_GROUP), WorkGroup.class, WorkGroup.OFFICE,
                        "group must be OFFICE or REMOTE", problems);
                Role role = parseEnum(value(record, COL_ROLE), Role.class, Role.EMPLOYEE,
                        "role must be EMPLOYEE or ADMIN", problems);

                if (!empCode.isEmpty() && !firstRowByCode.containsKey(codeKey)) {
                    firstRowByCode.put(codeKey, row);
                }
                if (!email.isEmpty() && !firstRowByEmail.containsKey(emailKey)) {
                    firstRowByEmail.put(emailKey, row);
                }
                if (problems.isEmpty()) {
                    validRows.add(new ValidRow(empCode, name, emailKey, group, role));
                } else {
                    errors.add(new RowError(row, empCode.isEmpty() ? null : empCode, String.join("; ", problems)));
                }
            }
        } catch (IOException | UncheckedIOException | IllegalArgumentException | IllegalStateException ex) {
            throw new BadRequestException("Could not read the CSV file: " + ex.getMessage());
        }

        if (validRows.isEmpty()) {
            return new UploadSummary(totalRows, 0, 0, 0, false, errors);
        }
        return apply(validRows, errors, totalRows);
    }

    private UploadSummary apply(List<ValidRow> rows, List<RowError> errors, int totalRows) {
        String adminCode = properties.admin().code().trim();
        // Keyed case-insensitively; if old data already holds "e1" and "E1", prefer the participant.
        Map<String, Employee> existing = employeeRepository.findAll().stream()
                .collect(Collectors.toMap(e -> codeKey(e.getEmpCode()), Function.identity(),
                        (a, b) -> b.isParticipant() && !a.isParticipant() ? b : a));
        Set<String> inFile = new HashSet<>();
        int created = 0;
        int updated = 0;

        List<Employee> toSave = new ArrayList<>();
        for (ValidRow row : rows) {
            String key = codeKey(row.empCode());
            inFile.add(key);
            // The seeded admin can join the draw but must never lose admin rights through a CSV.
            Role role = row.empCode().equalsIgnoreCase(adminCode) ? Role.ADMIN : row.role();
            // An existing employee keeps their stored empCode (its spelling is their login ID).
            Employee employee = existing.get(key);
            if (employee == null) {
                employee = Employee.builder()
                        .empCode(row.empCode())
                        .participant(true)
                        .build();
                created++;
            } else {
                updated++;
            }
            employee.setName(row.name());
            employee.setEmail(row.email());
            employee.setWorkGroup(row.group());
            employee.setRole(role);
            employee.setParticipant(true);
            toSave.add(employee);
        }

        int deactivated = 0;
        for (Employee employee : existing.values()) {
            if (employee.isParticipant() && !inFile.contains(codeKey(employee.getEmpCode()))) {
                employee.setParticipant(false);
                toSave.add(employee);
                deactivated++;
            }
        }
        employeeRepository.saveAll(toSave);

        boolean draftCleared = eventRepository.findFirstByStatusOrderByIdDesc(EventStatus.DRAFT)
                .map(event -> assignmentRepository.deleteAllForEvent(event.getId()) > 0)
                .orElse(false);

        log.info("CSV upload: {} rows, {} created, {} updated, {} deactivated, {} errors",
                totalRows, created, updated, deactivated, errors.size());
        return new UploadSummary(totalRows, created, updated, deactivated, draftCleared, errors);
    }

    /** Employee IDs are compared case-insensitively ("e1001" is the same person as "E1001"). */
    static String codeKey(String empCode) {
        return empCode == null ? "" : empCode.trim().toUpperCase(Locale.ROOT);
    }

    private static String readContent(MultipartFile file) {
        try {
            String content = new String(file.getBytes(), StandardCharsets.UTF_8);
            return content.startsWith("\uFEFF") ? content.substring(1) : content;
        } catch (IOException ex) {
            throw new BadRequestException("Could not read the uploaded file.");
        }
    }

    private static String value(CSVRecord record, String column) {
        if (!record.isMapped(column) || !record.isSet(column)) {
            return "";
        }
        String v = record.get(column);
        return v == null ? "" : v.trim();
    }

    private static <E extends Enum<E>> E parseEnum(String raw, Class<E> type, E defaultValue,
                                                   String error, List<String> problems) {
        if (raw.isEmpty()) {
            return defaultValue;
        }
        try {
            return Enum.valueOf(type, raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            problems.add(error + " (got '" + raw + "')");
            return defaultValue;
        }
    }
}
