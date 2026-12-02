package com.company.santa.service;

import com.company.santa.domain.Employee;
import com.company.santa.domain.Role;
import com.company.santa.domain.WishlistItem;
import com.company.santa.domain.WorkGroup;
import com.company.santa.dto.WishlistItemRequest;
import com.company.santa.dto.WishlistItemResponse;
import com.company.santa.dto.WishlistUploadSummary;
import com.company.santa.repository.AssignmentRepository;
import com.company.santa.repository.EmployeeRepository;
import com.company.santa.repository.EventRepository;
import com.company.santa.repository.GiftDelegationRepository;
import com.company.santa.repository.WishlistRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Comparator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class WishlistUploadAndCategoryTest {

    @Autowired
    private WishlistUploadService wishlistUploadService;
    @Autowired
    private WishlistService wishlistService;
    @Autowired
    private EventService eventService;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private EventRepository eventRepository;
    @Autowired
    private AssignmentRepository assignmentRepository;
    @Autowired
    private WishlistRepository wishlistRepository;
    @Autowired
    private GiftDelegationRepository delegationRepository;

    @BeforeEach
    void clean() {
        delegationRepository.deleteAll();
        wishlistRepository.deleteAll();
        assignmentRepository.deleteAll();
        eventRepository.deleteAll();
        employeeRepository.findAll().stream()
                .filter(e -> !e.getEmpCode().equals("admin"))
                .forEach(employeeRepository::delete);
    }

    private Employee employee(String code) {
        return employeeRepository.save(Employee.builder().empCode(code).name("Name " + code)
                .email(code.toLowerCase() + "@company.com").role(Role.EMPLOYEE).workGroup(WorkGroup.OFFICE)
                .participant(true).build());
    }

    private static MockMultipartFile xlsx(Object[]... rows) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Wishlist");
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < rows[r].length; c++) {
                    Object value = rows[r][c];
                    if (value instanceof Number n) {
                        row.createCell(c).setCellValue(n.doubleValue());
                    } else if (value != null) {
                        row.createCell(c).setCellValue(value.toString());
                    }
                }
            }
            workbook.write(out);
            return new MockMultipartFile("file", "wishlist.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
        }
    }

    private static final Object[] HEADER = {"empCode", "Preference 1", "Preference 2", "Preference 3", "Category"};

    @Test
    void uploadImportsRowsAndReportsErrors() throws IOException {
        Employee e1 = employee("E1");
        Employee e2 = employee("1002");
        eventService.createDraft("Xmas");

        WishlistUploadSummary summary = wishlistUploadService.upload(xlsx(
                HEADER,
                new Object[]{"E1", "Helmet", "Gloves", "Jacket", "Riding gear, BAGS"},
                new Object[]{"E1", "Mug", null, null, "Show pieces or Desk Items; Gaming chair"},
                new Object[]{1002, "Watch", null, null, "watches"},
                new Object[]{},
                new Object[]{"E9", "Book", null, null, null},
                new Object[]{"E1", null, "No first preference", null, null},
                new Object[]{"E1", null, null, null, null}));

        assertThat(summary.totalRows()).isEqualTo(5);
        assertThat(summary.imported()).isEqualTo(4);
        assertThat(summary.employees()).isEqualTo(2);
        assertThat(summary.errors()).hasSize(1);
        assertThat(summary.errors().get(0).row()).isEqualTo(6);
        assertThat(summary.errors().get(0).message()).contains("unknown empCode");

        Long eventId = summary.eventId();
        List<WishlistItem> e1Items = wishlistRepository.findByEventIdAndEmployeeId(eventId, e1.getId()).stream()
                .sorted(Comparator.comparing(WishlistItem::getId)).toList();
        assertThat(e1Items).extracting(WishlistItem::getPreference1).containsExactly("Helmet", "Mug", null);
        assertThat(e1Items.get(2).getPreference2()).isEqualTo("No first preference");
        assertThat(e1Items.get(0).getCategories()).isEqualTo("Riding Gear;Bags");
        assertThat(e1Items.get(0).getPreference3()).isEqualTo("Jacket");
        assertThat(e1Items.get(1).getCategories()).isEqualTo("Show pieces or Desk Items;Other");
        assertThat(e1Items.get(1).getOtherCategory()).isEqualTo("Gaming chair");

        assertThat(wishlistRepository.findByEventIdAndEmployeeId(eventId, e2.getId()))
                .extracting(WishlistItem::getCategories).containsExactly("Watches");
    }

    @Test
    void itemsNeedNoFirstPreferenceAndHaveNoLengthLimit() {
        Employee e1 = employee("E1");
        eventService.createDraft("Xmas");
        String longText = "x".repeat(2000);

        WishlistItemResponse saved = wishlistService.create(e1.getId(),
                new WishlistItemRequest("  ", longText, null, List.of("Other"), longText));

        WishlistItem item = wishlistRepository.findById(saved.id()).orElseThrow();
        assertThat(item.getPreference1()).isNull();
        assertThat(item.getPreference2()).hasSize(2000);
        assertThat(item.getOtherCategory()).hasSize(2000);

        assertThatThrownBy(() -> wishlistService.create(e1.getId(),
                new WishlistItemRequest(null, " ", null, List.of(), null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("at least one preference or category");
    }

    @Test
    void reUploadReplacesRowsOnlyForEmployeesInTheFile() throws IOException {
        Employee e1 = employee("E1");
        Employee e2 = employee("E2");
        eventService.createDraft("Xmas");
        wishlistService.create(e2.getId(), new WishlistItemRequest("Own item", null, null, null, null));

        wishlistUploadService.upload(xlsx(HEADER, new Object[]{"E1", "Helmet", null, null, null}));
        wishlistUploadService.upload(xlsx(HEADER,
                new Object[]{"E1", "Shoes", null, null, "Shoe"},
                new Object[]{"E1", "Bag", null, null, "Bags"}));

        Long eventId = eventRepository.findTopByOrderByIdDesc().orElseThrow().getId();
        assertThat(wishlistRepository.findByEventIdAndEmployeeId(eventId, e1.getId()))
                .extracting(WishlistItem::getPreference1).containsExactlyInAnyOrder("Shoes", "Bag");
        assertThat(wishlistRepository.findByEventIdAndEmployeeId(eventId, e2.getId()))
                .extracting(WishlistItem::getPreference1).containsExactly("Own item");
    }

    @Test
    void uploadRequiresEventAndValidHeader() throws IOException {
        employee("E1");
        assertThatThrownBy(() -> wishlistUploadService.upload(xlsx(HEADER, new Object[]{"E1", "Helmet"})))
                .isInstanceOf(ConflictException.class);

        eventService.createDraft("Xmas");
        assertThatThrownBy(() -> wishlistUploadService.upload(xlsx(new Object[]{"code", "wish"})))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("empcode");

        MockMultipartFile notExcel = new MockMultipartFile("file", "x.xlsx", "text/plain", "hello".getBytes());
        assertThatThrownBy(() -> wishlistUploadService.upload(notExcel))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining(".xlsx");
    }

    @Test
    void categoriesAreValidatedOnCreateAndUpdate() {
        Employee e1 = employee("E1");
        eventService.createDraft("Xmas");

        WishlistItemResponse item = wishlistService.create(e1.getId(),
                new WishlistItemRequest("Helmet", null, null, List.of("bags", "Riding Gear", "Other"), " Gaming chair "));
        assertThat(item.categories()).containsExactly("Riding Gear", "Bags", "Other");
        assertThat(item.otherCategory()).isEqualTo("Gaming chair");

        WishlistItemResponse updated = wishlistService.update(e1.getId(), item.id(),
                new WishlistItemRequest("Helmet", null, null, List.of("Bags"), "ignored"));
        assertThat(updated.categories()).containsExactly("Bags");
        assertThat(updated.otherCategory()).isNull();

        assertThatThrownBy(() -> wishlistService.create(e1.getId(),
                new WishlistItemRequest("X", null, null, List.of("Cars"), null)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("Cars");
        assertThatThrownBy(() -> wishlistService.create(e1.getId(),
                new WishlistItemRequest("X", null, null, List.of("Other"), " ")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("Other");

        assertThat(wishlistService.list(e1.getId()).categoryOptions()).contains("Riding Gear", "Other");
    }

    @Test
    void parseCategoriesMapsUnknownValuesToOther() {
        var parsed = WishlistUploadService.parseCategories("Other: Books, watches,  sun glasses ,Perfume");
        assertThat(parsed.categories()).containsExactly("Other", "Watches", "Sun glasses");
        assertThat(parsed.other()).isEqualTo("Books, Perfume");
        assertThat(WishlistUploadService.parseCategories(" ").categories()).isEmpty();
    }
}
