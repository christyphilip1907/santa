package com.company.santa.service;

import com.company.santa.domain.Assignment;
import com.company.santa.domain.Employee;
import com.company.santa.domain.Event;
import com.company.santa.repository.AssignmentRepository;
import com.company.santa.repository.EmployeeRepository;
import com.company.santa.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds an Excel file of a draw so the admin can verify it before "Confirm &amp; send".
 * Sheet "Draw" lists every giver/receiver pair, sheet "Checks" runs the same rules as the algorithm.
 */
@Service
@RequiredArgsConstructor
public class DrawExportService {

    public static final String CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String[] HEADERS = {"#", "Giver ID", "Giver name", "Giver e-mail", "Giver group",
            "Receiver ID", "Receiver name", "Receiver e-mail", "Receiver group", "Check", "E-mail status"};

    private final EventRepository eventRepository;
    private final AssignmentRepository assignmentRepository;
    private final EmployeeRepository employeeRepository;

    public record ExportFile(String fileName, byte[] content) {
    }

    @Transactional(readOnly = true)
    public ExportFile export(Long eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Event not found."));
        List<Assignment> assignments = assignmentRepository.findDetailedByEventId(eventId);
        if (assignments.isEmpty()) {
            throw new ConflictException("This event has no draw yet. Generate the draw first.");
        }

        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(wb);
            writeDrawSheet(wb, styles, assignments);
            writeChecksSheet(wb, styles, event, assignments);
            wb.write(out);
            return new ExportFile(fileName(event), out.toByteArray());
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not build the Excel file", ex);
        }
    }

    private void writeDrawSheet(Workbook wb, Styles styles, List<Assignment> assignments) {
        Sheet sheet = wb.createSheet("Draw");
        Row header = sheet.createRow(0);
        for (int i = 0; i < HEADERS.length; i++) {
            header.createCell(i).setCellValue(HEADERS[i]);
            header.getCell(i).setCellStyle(styles.header);
        }
        int rowIndex = 1;
        for (Assignment a : assignments) {
            Employee giver = a.getGiver();
            Employee receiver = a.getReceiver();
            String check = check(a);
            Row row = sheet.createRow(rowIndex);
            row.createCell(0).setCellValue(rowIndex);
            row.createCell(1).setCellValue(giver.getEmpCode());
            row.createCell(2).setCellValue(giver.getName());
            row.createCell(3).setCellValue(giver.getEmail());
            row.createCell(4).setCellValue(giver.getWorkGroup().name());
            row.createCell(5).setCellValue(receiver.getEmpCode());
            row.createCell(6).setCellValue(receiver.getName());
            row.createCell(7).setCellValue(receiver.getEmail());
            row.createCell(8).setCellValue(receiver.getWorkGroup().name());
            row.createCell(9).setCellValue(check);
            row.getCell(9).setCellStyle("OK".equals(check) ? styles.ok : styles.problem);
            row.createCell(10).setCellValue(a.getMsgStatus().name());
            rowIndex++;
        }
        sheet.createFreezePane(0, 1);
        sheet.setAutoFilter(new CellRangeAddress(0, rowIndex - 1, 0, HEADERS.length - 1));
        fitColumns(sheet, HEADERS.length);
    }

    private static String check(Assignment a) {
        if (a.getGiver().getId().equals(a.getReceiver().getId())) {
            return "Gives to themselves";
        }
        if (a.getGiver().getWorkGroup() != a.getReceiver().getWorkGroup()) {
            return "Different group";
        }
        return "OK";
    }

    private void writeChecksSheet(Workbook wb, Styles styles, Event event, List<Assignment> assignments) {
        Set<Long> givers = new HashSet<>();
        Map<Long, Integer> received = new HashMap<>();
        int duplicateGivers = 0;
        int selfMatches = 0;
        int crossGroup = 0;
        for (Assignment a : assignments) {
            if (!givers.add(a.getGiver().getId())) {
                duplicateGivers++;
            }
            received.merge(a.getReceiver().getId(), 1, Integer::sum);
            if (a.getGiver().getId().equals(a.getReceiver().getId())) {
                selfMatches++;
            } else if (a.getGiver().getWorkGroup() != a.getReceiver().getWorkGroup()) {
                crossGroup++;
            }
        }
        long duplicateReceivers = received.values().stream().filter(count -> count > 1).count();
        long giversWithoutGift = givers.stream().filter(id -> !received.containsKey(id)).count();
        List<String> missing = new ArrayList<>();
        for (Employee e : employeeRepository.findByParticipantTrueOrderByIdAsc()) {
            if (!givers.contains(e.getId())) {
                missing.add(e.getName() + " (" + e.getEmpCode() + ")");
            }
        }
        boolean allOk = duplicateGivers == 0 && duplicateReceivers == 0 && giversWithoutGift == 0
                && selfMatches == 0 && crossGroup == 0 && missing.isEmpty();

        Sheet sheet = wb.createSheet("Checks");
        int r = 0;
        r = info(sheet, styles, r, "Event", event.getName());
        r = info(sheet, styles, r, "Status", event.getStatus().name());
        r = info(sheet, styles, r, "Exported at", ZonedDateTime.now(ZoneId.systemDefault()).format(TIMESTAMP));
        r = info(sheet, styles, r, "Participants in the draw", String.valueOf(assignments.size()));
        r++;
        r = checkRow(sheet, styles, r, "Everyone gives exactly one gift", duplicateGivers == 0,
                duplicateGivers + " giver(s) appear more than once");
        r = checkRow(sheet, styles, r, "Everyone receives exactly one gift",
                duplicateReceivers == 0 && giversWithoutGift == 0,
                duplicateReceivers + " receive more than one, " + giversWithoutGift + " receive nothing");
        r = checkRow(sheet, styles, r, "Nobody gives to themselves", selfMatches == 0, selfMatches + " found");
        r = checkRow(sheet, styles, r, "Givers and receivers are in the same group (OFFICE/REMOTE)", crossGroup == 0,
                crossGroup + " pair(s) cross groups");
        r = checkRow(sheet, styles, r, "All active participants are in the draw", missing.isEmpty(),
                "Missing: " + String.join(", ", missing));
        r++;
        Row result = sheet.createRow(r);
        result.createCell(0).setCellValue("Result");
        result.getCell(0).setCellStyle(styles.header);
        result.createCell(1).setCellValue(allOk ? "All checks passed" : "Problems found - re-shuffle before sending");
        result.getCell(1).setCellStyle(allOk ? styles.ok : styles.problem);
        fitColumns(sheet, 3);
    }

    private static int info(Sheet sheet, Styles styles, int r, String label, String value) {
        Row row = sheet.createRow(r);
        row.createCell(0).setCellValue(label);
        row.getCell(0).setCellStyle(styles.header);
        row.createCell(1).setCellValue(value);
        return r + 1;
    }

    private static int checkRow(Sheet sheet, Styles styles, int r, String label, boolean ok, String problem) {
        Row row = sheet.createRow(r);
        row.createCell(0).setCellValue(label);
        row.createCell(1).setCellValue(ok ? "OK" : "PROBLEM");
        row.getCell(1).setCellStyle(ok ? styles.ok : styles.problem);
        if (!ok) {
            row.createCell(2).setCellValue(problem);
        }
        return r + 1;
    }

    /** Sets column widths from the text length (autoSizeColumn needs system fonts, which slim Docker images lack). */
    private static void fitColumns(Sheet sheet, int columns) {
        int[] widths = new int[columns];
        for (Row row : sheet) {
            for (int i = 0; i < columns; i++) {
                var cell = row.getCell(i);
                if (cell != null) {
                    widths[i] = Math.max(widths[i], new DataFormatter().formatCellValue(cell).length());
                }
            }
        }
        for (int i = 0; i < columns; i++) {
            sheet.setColumnWidth(i, Math.min(Math.max(widths[i], 4) + 3, 80) * 256);
        }
    }

    static String fileName(Event event) {
        String safe = event.getName().replaceAll("[^A-Za-z0-9._-]+", "-").replaceAll("(^-+|-+$)", "");
        return (safe.isEmpty() ? "secret-santa" : safe) + "-draw.xlsx";
    }

    private static final class Styles {
        final CellStyle header;
        final CellStyle ok;
        final CellStyle problem;

        Styles(Workbook wb) {
            Font bold = wb.createFont();
            bold.setBold(true);
            header = wb.createCellStyle();
            header.setFont(bold);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            header.setBorderBottom(BorderStyle.THIN);
            ok = filled(wb, IndexedColors.LIGHT_GREEN, null);
            problem = filled(wb, IndexedColors.ROSE, bold);
        }

        private static CellStyle filled(Workbook wb, IndexedColors color, Font font) {
            CellStyle style = wb.createCellStyle();
            style.setFillForegroundColor(color.getIndex());
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            if (font != null) {
                style.setFont(font);
            }
            return style;
        }
    }
}
