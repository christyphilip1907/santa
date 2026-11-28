package com.company.santa.service;

import com.company.santa.domain.Employee;
import com.company.santa.domain.Event;
import com.company.santa.domain.WishlistCategories;
import com.company.santa.domain.WishlistItem;
import com.company.santa.dto.RowError;
import com.company.santa.dto.WishlistUploadSummary;
import com.company.santa.repository.EmployeeRepository;
import com.company.santa.repository.EventRepository;
import com.company.santa.repository.WishlistRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Initial load of wishlists from an Excel (.xlsx) file with the columns
 * empCode | Preference 1 | Preference 2 | Preference 3 | Category.
 * Rows are attached to the latest event. For every employee in the file, their existing rows for
 * that event are replaced by the rows from the file, so uploading the same file twice is safe.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WishlistUploadService {

    static final String COL_EMP_CODE = "empcode";
    static final String COL_PREF1 = "preference1";
    static final String COL_PREF2 = "preference2";
    static final String COL_PREF3 = "preference3";
    static final String COL_CATEGORY = "category";

    private static final Map<String, String> HEADER_ALIASES = Map.ofEntries(
            Map.entry("empcode", COL_EMP_CODE),
            Map.entry("employeecode", COL_EMP_CODE),
            Map.entry("employeeid", COL_EMP_CODE),
            Map.entry("empid", COL_EMP_CODE),
            Map.entry("preference1", COL_PREF1),
            Map.entry("pref1", COL_PREF1),
            Map.entry("preference2", COL_PREF2),
            Map.entry("pref2", COL_PREF2),
            Map.entry("preference3", COL_PREF3),
            Map.entry("pref3", COL_PREF3),
            Map.entry("category", COL_CATEGORY),
            Map.entry("categories", COL_CATEGORY));

    private static final int MAX_PREFERENCE = 500;
    private static final int MAX_OTHER = 100;

    private final EventRepository eventRepository;
    private final EmployeeRepository employeeRepository;
    private final WishlistRepository wishlistRepository;

    private record ParsedRow(Long employeeId, String pref1, String pref2, String pref3,
                             String categories, String otherCategory) {
    }

    record ParsedCategories(List<String> categories, String other) {
    }

    @Transactional
    public WishlistUploadSummary upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Please choose a non-empty Excel (.xlsx) file.");
        }
        Event event = eventRepository.findTopByOrderByIdDesc()
                .orElseThrow(() -> new ConflictException("Create an event first so the wishlists can be attached to it."));

        Map<String, Employee> employees = employeeRepository.findAll().stream()
                .collect(Collectors.toMap(e -> UploadService.codeKey(e.getEmpCode()), Function.identity(),
                        (a, b) -> b.isParticipant() && !a.isParticipant() ? b : a));

        List<ParsedRow> rows = new ArrayList<>();
        List<RowError> errors = new ArrayList<>();
        int totalRows = 0;

        try (InputStream in = file.getInputStream(); Workbook workbook = new XSSFWorkbook(in)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BadRequestException("The Excel file has no sheets.");
            }
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();

            Row headerRow = sheet.getRow(sheet.getFirstRowNum());
            Map<String, Integer> columns = readHeader(headerRow, formatter, evaluator);
            List<String> missing = List.of(COL_EMP_CODE, COL_PREF1).stream()
                    .filter(c -> !columns.containsKey(c)).toList();
            if (headerRow == null || !missing.isEmpty()) {
                throw new BadRequestException("The first row must be the header: "
                        + "empCode | Preference 1 | Preference 2 | Preference 3 | Category. Missing: "
                        + (headerRow == null ? "header row" : String.join(", ", missing)));
            }

            for (int r = headerRow.getRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                String empCode = cell(row, columns.get(COL_EMP_CODE), formatter, evaluator);
                String pref1 = cell(row, columns.get(COL_PREF1), formatter, evaluator);
                String pref2 = cell(row, columns.get(COL_PREF2), formatter, evaluator);
                String pref3 = cell(row, columns.get(COL_PREF3), formatter, evaluator);
                String category = cell(row, columns.get(COL_CATEGORY), formatter, evaluator);
                if (empCode.isEmpty() && pref1.isEmpty() && pref2.isEmpty() && pref3.isEmpty() && category.isEmpty()) {
                    continue;
                }
                totalRows++;
                long excelRow = r + 1L;
                List<String> problems = new ArrayList<>();

                Employee employee = null;
                if (empCode.isEmpty()) {
                    problems.add("empCode is required");
                } else {
                    employee = employees.get(UploadService.codeKey(empCode));
                    if (employee == null) {
                        problems.add("unknown empCode (upload the employee CSV first)");
                    }
                }
                if (pref1.isEmpty()) {
                    problems.add("Preference 1 is required");
                }
                checkLength(pref1, "Preference 1", problems);
                checkLength(pref2, "Preference 2", problems);
                checkLength(pref3, "Preference 3", problems);

                ParsedCategories parsed = parseCategories(category);
                if (parsed.other() != null && parsed.other().length() > MAX_OTHER) {
                    problems.add("custom category text must be at most " + MAX_OTHER + " characters");
                }

                if (problems.isEmpty()) {
                    rows.add(new ParsedRow(employee.getId(), pref1, emptyToNull(pref2), emptyToNull(pref3),
                            WishlistCategories.join(parsed.categories()), parsed.other()));
                } else {
                    errors.add(new RowError(excelRow, empCode.isEmpty() ? null : empCode, String.join("; ", problems)));
                }
            }
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof ApiException api) {
                throw api;
            }
            throw new BadRequestException("Could not read the file. Please upload a valid Excel .xlsx file.");
        }

        Set<Long> employeeIds = rows.stream().map(ParsedRow::employeeId).collect(Collectors.toCollection(LinkedHashSet::new));
        if (!employeeIds.isEmpty()) {
            Long eventId = event.getId();
            wishlistRepository.deleteForEmployees(eventId, employeeIds);
            Event eventRef = eventRepository.getReferenceById(eventId);
            Map<Long, Employee> refs = new HashMap<>();
            List<WishlistItem> items = rows.stream()
                    .map(p -> WishlistItem.builder()
                            .event(eventRef)
                            .employee(refs.computeIfAbsent(p.employeeId(), employeeRepository::getReferenceById))
                            .preference1(p.pref1())
                            .preference2(p.pref2())
                            .preference3(p.pref3())
                            .categories(p.categories())
                            .otherCategory(p.otherCategory())
                            .build())
                    .toList();
            wishlistRepository.saveAll(items);
        }

        log.info("Wishlist upload for event {}: {} rows, {} imported for {} employees, {} errors",
                event.getId(), totalRows, rows.size(), employeeIds.size(), errors.size());
        return new WishlistUploadSummary(event.getId(), event.getName(), totalRows, rows.size(), employeeIds.size(), errors);
    }

    /**
     * Splits a Category cell like "Bags, Watches, Gaming chair" into known categories. Values that
     * are not in the list (and "Other: ..." entries) are stored as "Other" with the text kept.
     */
    static ParsedCategories parseCategories(String raw) {
        if (raw == null || raw.isBlank()) {
            return new ParsedCategories(List.of(), null);
        }
        Set<String> categories = new LinkedHashSet<>();
        List<String> otherTexts = new ArrayList<>();
        for (String token : raw.split("[,;\\n\\r|]+")) {
            String value = token.trim();
            if (value.isEmpty()) {
                continue;
            }
            Optional<String> known = WishlistCategories.match(value);
            if (known.isPresent()) {
                categories.add(known.get());
                continue;
            }
            String lower = value.toLowerCase(Locale.ROOT);
            if (lower.startsWith("other") && value.length() > 5
                    && (value.charAt(5) == ':' || value.charAt(5) == '-' || value.charAt(5) == '(')) {
                value = value.substring(6).replace(")", "").trim();
            }
            categories.add(WishlistCategories.OTHER);
            if (!value.isEmpty()) {
                otherTexts.add(value);
            }
        }
        String other = otherTexts.isEmpty() ? null : String.join(", ", otherTexts);
        return new ParsedCategories(List.copyOf(categories), other);
    }

    private static Map<String, Integer> readHeader(Row header, DataFormatter formatter, FormulaEvaluator evaluator) {
        Map<String, Integer> columns = new LinkedHashMap<>();
        if (header == null) {
            return columns;
        }
        for (Cell cell : header) {
            String normalized = formatter.formatCellValue(cell, evaluator)
                    .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            String column = HEADER_ALIASES.get(normalized);
            if (column != null) {
                columns.putIfAbsent(column, cell.getColumnIndex());
            }
        }
        return columns;
    }

    private static String cell(Row row, Integer index, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (index == null) {
            return "";
        }
        Cell cell = row.getCell(index);
        return cell == null ? "" : formatter.formatCellValue(cell, evaluator).trim();
    }

    private static void checkLength(String value, String label, List<String> problems) {
        if (value.length() > MAX_PREFERENCE) {
            problems.add(label + " must be at most " + MAX_PREFERENCE + " characters");
        }
    }

    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
