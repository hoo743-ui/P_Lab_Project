package com.plab.backend.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plab.backend.inspection.InspectionRequestLookup.Condition;
import com.plab.backend.inspection.InspectionRequestLookup.JudgmentContext;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest(properties = "plab.inspection.read-enabled=true")
@AutoConfigureMockMvc
@Transactional
class InspectionRequestControllerTest {

    private static final String PATH = "/api/inspection-requests";
    private static final long REQUEST = 40_101;
    private static final long ADMIN = 40_201;
    private static final long EQUIPMENT = 40_301;
    private static final long SESSION = 40_401;
    private static final long LINK = 40_501;
    private static final long ITEM = 40_601;
    private static final long JUDGMENT = 40_701;
    private static final LocalDateTime REQUEST_TIME = LocalDateTime.of(2026, 12, 9, 4, 0);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private InspectionRequestLookup lookup;

    @Test
    @WithMockUser
    void listCountsRequestsOnceAndReturnsSensorsInItemOrder() throws Exception {
        insertDetailFixture();
        mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].request_id").value(REQUEST))
                .andExpect(jsonPath("$.data.items[0].requested_by_name").value("Inspection administrator"))
                .andExpect(jsonPath("$.data.items[0].equipment_codes[0]").value("INS-01"))
                .andExpect(jsonPath("$.data.items[0].sensors[0]").value("Reservoirs"))
                .andExpect(jsonPath("$.data.items[0].sensors[1]").value("TP2"))
                .andExpect(jsonPath("$.data.items[0].total_item_count").value(2))
                .andExpect(jsonPath("$.data.items[0].checked_item_count").value(1))
                .andExpect(jsonPath("$.data.items[0].created_at").value("2026-12-09T04:00:00Z"))
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.total_elements").value(1))
                .andExpect(jsonPath("$.data.has_next").value(false));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void filterAndPagingOrderByTimestampAndThenId() throws Exception {
        insertDetailFixture();
        insertRequest(REQUEST + 1, "PENDING_CHECK", REQUEST_TIME);
        insertRequest(REQUEST + 2, "PENDING_CHECK", REQUEST_TIME.minusHours(1));
        insertRequest(REQUEST + 3, "COMPLETED", REQUEST_TIME.plusHours(1));

        mockMvc.perform(get(PATH).param("status", "PENDING_CHECK").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].request_id").value(REQUEST + 1))
                .andExpect(jsonPath("$.data.total_elements").value(3))
                .andExpect(jsonPath("$.data.has_next").value(true));
        mockMvc.perform(get(PATH).param("status", "PENDING_CHECK").param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].request_id").value(REQUEST))
                .andExpect(jsonPath("$.data.items[0].total_item_count").value(2))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.total_elements").value(3));
        mockMvc.perform(get(PATH).param("status", "PENDING_CHECK").param("page", "2").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].request_id").value(REQUEST + 2))
                .andExpect(jsonPath("$.data.has_next").value(false));
    }

    @Test
    @WithMockUser
    void fieldUserGetsDetailWithEquipmentAnalysisAndMaintenanceRecords() throws Exception {
        insertDetailFixture();

        mockMvc.perform(get(PATH + "/{id}", REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.request_id").value(REQUEST))
                .andExpect(jsonPath("$.data.analysis_id").value(SESSION))
                .andExpect(jsonPath("$.data.requested_by.id").value(ADMIN))
                .andExpect(jsonPath("$.data.requested_by.name").value("Inspection administrator"))
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].item_id").value(ITEM))
                .andExpect(jsonPath("$.data.items[0].judgment_id").value(JUDGMENT))
                .andExpect(jsonPath("$.data.items[0].equipment_id").value(EQUIPMENT))
                .andExpect(jsonPath("$.data.items[0].equipment_code").value("INS-01"))
                .andExpect(jsonPath("$.data.items[0].equipment_name").value("Inspection pump"))
                .andExpect(jsonPath("$.data.items[0].health_score").value(19.5))
                .andExpect(jsonPath("$.data.items[0].condition").value("DANGER"))
                .andExpect(jsonPath("$.data.items[0].sensor").value("Reservoirs"))
                .andExpect(jsonPath("$.data.items[0].checked").value(true))
                .andExpect(jsonPath("$.data.items[0].checked_at").value("2026-12-09T04:00:00Z"))
                .andExpect(jsonPath("$.data.items[0].maintenance_record_ids[0]").value(40_801))
                .andExpect(jsonPath("$.data.items[0].can_write_maintenance").value(true))
                .andExpect(jsonPath("$.data.items[1].maintenance_record_ids").isEmpty())
                .andExpect(jsonPath("$.data.items[1].can_write_maintenance").value(false))
                .andExpect(jsonPath("$.data.total_item_count").value(2))
                .andExpect(jsonPath("$.data.checked_item_count").value(1))
                .andExpect(jsonPath("$.data.closes_at").exists());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void administratorCanReadButCannotWriteMaintenance() throws Exception {
        insertDetailFixture();

        mockMvc.perform(get(PATH + "/{id}", REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].can_write_maintenance").value(false));
    }

    @Test
    @WithMockUser
    void fieldUserCannotWriteAfterDeadlineEvenBeforeStatusChanges() throws Exception {
        insertDetailFixture();
        jdbc.update("UPDATE inspection_requests SET closes_at = ? WHERE request_id = ?",
                Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1)), REQUEST);

        mockMvc.perform(get(PATH + "/{id}", REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].can_write_maintenance").value(false));
    }

    @Test
    @WithMockUser
    void emptyListAndMissingDetailDoNotCallAnalysisLookup() throws Exception {
        mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty())
                .andExpect(jsonPath("$.data.total_elements").value(0))
                .andExpect(jsonPath("$.data.has_next").value(false));
        mockMvc.perform(get(PATH + "/{id}", REQUEST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("inspection_request_not_found"));
        verifyNoInteractions(lookup);
    }

    @Test
    @WithMockUser
    void invalidStatusAndPageAreRejected() throws Exception {
        mockMvc.perform(get(PATH).param("status", "INVALID")).andExpect(status().isBadRequest());
        mockMvc.perform(get(PATH).param("page", "-1")).andExpect(status().isBadRequest());
        mockMvc.perform(get(PATH).param("size", "101")).andExpect(status().isBadRequest());
    }

    @Test
    void bothRoutesRequireAuthentication() throws Exception {
        mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));
        mockMvc.perform(get(PATH + "/{id}", REQUEST)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));
    }

    private void insertDetailFixture() {
        jdbc.update("""
                INSERT INTO users (user_id, email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, 'Inspection administrator', 'ADMIN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, ADMIN, UUID.randomUUID() + "@example.com", UUID.randomUUID().toString());
        jdbc.update("""
                INSERT INTO equipments (equipment_id, equipment_code, equipment_name, created_at, updated_at)
                VALUES (?, 'INS-01', 'Inspection pump', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, EQUIPMENT);
        insertRequest(REQUEST, "PENDING_CHECK", REQUEST_TIME);
        jdbc.update("""
                INSERT INTO inspection_request_equipments
                (request_equipment_id, request_id, session_id, equipment_id, created_at, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, LINK, REQUEST, SESSION, EQUIPMENT);
        insertItem(ITEM, JUDGMENT, true);
        insertItem(ITEM + 1, JUDGMENT + 1, false);
        jdbc.update("""
                INSERT INTO maintenance_records
                (record_id, item_id, user_id, maintenance_date, part_name, action_description, status,
                 is_edited, version, created_at, updated_at)
                VALUES (40801, ?, ?, CURRENT_DATE, 'Valve', 'Checked', 'SUBMITTED', false, 1,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, ITEM, ADMIN);
        when(lookup.findByJudgmentIds(List.of(JUDGMENT, JUDGMENT + 1))).thenReturn(Map.of(
                JUDGMENT, new JudgmentContext(SESSION, EQUIPMENT, "Reservoirs", new BigDecimal("19.50"), Condition.DANGER),
                JUDGMENT + 1, new JudgmentContext(SESSION, EQUIPMENT, "TP2", new BigDecimal("19.50"), Condition.DANGER)));
    }

    private void insertRequest(long id, String status, LocalDateTime requestedAt) {
        jdbc.update("""
                INSERT INTO inspection_requests
                (request_id, session_id, admin_id, memo, status, requested_at, closes_at, created_at, updated_at)
                VALUES (?, ?, ?, 'Check valve', ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, SESSION, ADMIN, status, Timestamp.valueOf(requestedAt),
                Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC).plusDays(1)));
    }

    private void insertItem(long id, long judgmentId, boolean checked) {
        jdbc.update("""
                INSERT INTO inspection_items
                (item_id, request_id, request_equipment_id, judgment_id, checked, checked_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, REQUEST, LINK, judgmentId, checked, checked ? Timestamp.valueOf(REQUEST_TIME) : null);
    }
}

@SpringBootTest
class InspectionRequestRoutesDisabledTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping routes;

    @Test
    void applicationStartsWithoutLookupAndDoesNotRegisterEitherRoute() {
        assertThat(routes.getHandlerMethods().keySet())
                .noneMatch(mapping -> mapping.getPatternValues().stream()
                        .anyMatch(path -> path.startsWith("/api/inspection-requests")));
    }
}
