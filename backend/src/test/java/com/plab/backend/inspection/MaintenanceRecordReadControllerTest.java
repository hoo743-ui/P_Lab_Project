package com.plab.backend.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Optional;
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
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest(properties = "plab.maintenance.read-enabled=true")
@AutoConfigureMockMvc
@Transactional
class MaintenanceRecordReadControllerTest {

    private static final String PATH = "/api/maintenance-records";
    private static final long AUTHOR = 81_101;
    private static final long REQUEST = 81_201;
    private static final long EQUIPMENT = 81_301;
    private static final long ITEM = 81_401;
    private static final long RECORD = 81_501;
    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 12, 9, 2, 0);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private MaintenanceRecordLookup lookup;

    @Test
    @WithMockUser(username = "another-field-user@example.com", roles = "USER")
    void fieldUserCanListAndReadAnotherFieldUsersRecords() throws Exception {
        insertFixture();

        mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(3)))
                .andExpect(jsonPath("$.data.items[0].record_id").value(RECORD + 1))
                .andExpect(jsonPath("$.data.items[0].author_name").value("Field author"))
                .andExpect(jsonPath("$.data.items[0].equipment_code").value("MAINT-81"))
                .andExpect(jsonPath("$.data.items[0].equipment_name").value("Inspection pump"))
                .andExpect(jsonPath("$.data.items[0].sensor").value("Reservoirs"))
                .andExpect(jsonPath("$.data.items[0].created_at").value("2026-12-09T02:00:00Z"))
                .andExpect(jsonPath("$.data.items[0].is_edited").value(true))
                .andExpect(jsonPath("$.data.items[1].record_id").value(RECORD))
                .andExpect(jsonPath("$.data.items[2].record_id").value(RECORD + 2))
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.total_elements").value(3))
                .andExpect(jsonPath("$.data.has_next").value(false));

        mockMvc.perform(get(PATH + "/{id}", RECORD + 1))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"3\""))
                .andExpect(jsonPath("$.data.record_id").value(RECORD + 1))
                .andExpect(jsonPath("$.data.request_id").value(REQUEST))
                .andExpect(jsonPath("$.data.inspection_item_id").value(ITEM))
                .andExpect(jsonPath("$.data.equipment_id").value(EQUIPMENT))
                .andExpect(jsonPath("$.data.equipment_code").value("MAINT-81"))
                .andExpect(jsonPath("$.data.equipment_name").value("Inspection pump"))
                .andExpect(jsonPath("$.data.maintenance_date").value("2026-12-04"))
                .andExpect(jsonPath("$.data.part_name").value("Valve"))
                .andExpect(jsonPath("$.data.action_description").value("Replaced seal"))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.author.id").value(AUTHOR))
                .andExpect(jsonPath("$.data.author.name").value("Field author"))
                .andExpect(jsonPath("$.data.confirmed_at").value("2026-12-09T03:00:00Z"))
                .andExpect(jsonPath("$.data.is_edited").value(true))
                .andExpect(jsonPath("$.data.version").value(3))
                .andExpect(jsonPath("$.data.created_at").value("2026-12-09T02:00:00Z"))
                .andExpect(jsonPath("$.data.updated_at").value("2026-12-09T04:00:00Z"))
                .andExpect(jsonPath("$.data.sensor").value("Reservoirs"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReadAndFilterByStatusRequestAndEquipment() throws Exception {
        insertFixture();

        mockMvc.perform(get(PATH).param("request_id", Long.toString(REQUEST)).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].record_id").value(RECORD + 1))
                .andExpect(jsonPath("$.data.total_elements").value(2))
                .andExpect(jsonPath("$.data.has_next").value(true));
        mockMvc.perform(get(PATH).param("request_id", Long.toString(REQUEST)).param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].record_id").value(RECORD))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.total_elements").value(2))
                .andExpect(jsonPath("$.data.has_next").value(false));
        mockMvc.perform(get(PATH).param("status", "CONFIRMED")
                        .param("request_id", Long.toString(REQUEST)).param("equipment_id", Long.toString(EQUIPMENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].record_id").value(RECORD + 1));
        mockMvc.perform(get(PATH).param("equipment_id", Long.toString(EQUIPMENT + 1)).param("status", "CONFIRMED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].record_id").value(RECORD + 2))
                .andExpect(jsonPath("$.data.total_elements").value(1));
        mockMvc.perform(get(PATH + "/{id}", RECORD))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""))
                .andExpect(jsonPath("$.data.confirmed_at").value((Object) null));
    }

    @Test
    @WithMockUser
    void emptyListAndMissingRecordDoNotReadSensorKeys() throws Exception {
        mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty())
                .andExpect(jsonPath("$.data.total_elements").value(0))
                .andExpect(jsonPath("$.data.has_next").value(false));
        mockMvc.perform(get(PATH + "/{id}", RECORD))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("maintenance_record_not_found"));
        verifyNoInteractions(lookup);
    }

    @Test
    @WithMockUser
    void invalidFiltersAreRejected() throws Exception {
        mockMvc.perform(get(PATH).param("status", "UNKNOWN")).andExpect(status().isBadRequest());
        mockMvc.perform(get(PATH).param("request_id", "0")).andExpect(status().isBadRequest());
        mockMvc.perform(get(PATH).param("equipment_id", "abc")).andExpect(status().isBadRequest());
        mockMvc.perform(get(PATH).param("page", "-1")).andExpect(status().isBadRequest());
        mockMvc.perform(get(PATH).param("size", "101")).andExpect(status().isBadRequest());
    }

    @Test
    void bothRoutesRequireAuthentication() throws Exception {
        mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));
        mockMvc.perform(get(PATH + "/{id}", RECORD)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));
    }

    private void insertFixture() {
        jdbc.update("""
                INSERT INTO users (user_id, email, password, name, role, created_at, updated_at)
                VALUES (?, 'record-author@example.com', ?, 'Field author', 'USER', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, AUTHOR, UUID.randomUUID().toString());
        insertItem(ITEM, REQUEST, EQUIPMENT);
        insertItem(ITEM + 1, REQUEST + 1, EQUIPMENT + 1);
        insertRecord(RECORD, ITEM, CREATED, false);
        insertRecord(RECORD + 1, ITEM, CREATED, true);
        insertRecord(RECORD + 2, ITEM + 1, CREATED.minusHours(1), true);
        when(lookup.findSensorKeyByJudgmentId(ITEM + 100)).thenReturn(Optional.of("Reservoirs"));
        when(lookup.findSensorKeyByJudgmentId(ITEM + 101)).thenReturn(Optional.of("Outlet"));
    }

    private void insertItem(long item, long request, long equipment) {
        jdbc.update("""
                INSERT INTO equipments (equipment_id, equipment_code, equipment_name, created_at, updated_at)
                VALUES (?, ?, 'Inspection pump', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, equipment, equipment == EQUIPMENT ? "MAINT-81" : "MAINT-82");
        jdbc.update("""
                INSERT INTO inspection_request_equipments
                (request_equipment_id, request_id, session_id, equipment_id, created_at, updated_at)
                VALUES (?, ?, 80001, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, item + 200, request, equipment);
        jdbc.update("""
                INSERT INTO inspection_items
                (item_id, request_id, request_equipment_id, judgment_id, checked, created_at, updated_at)
                VALUES (?, ?, ?, ?, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, item, request, item + 200, item + 100);
    }

    private void insertRecord(long record, long item, LocalDateTime created, boolean confirmed) {
        jdbc.update("""
                INSERT INTO maintenance_records
                (record_id, item_id, user_id, maintenance_date, part_name, action_description, status,
                 confirmed_at, is_edited, version, created_at, updated_at)
                VALUES (?, ?, ?, DATE '2026-12-04', 'Valve', 'Replaced seal', ?, ?, ?, ?, ?, ?)
                """, record, item, AUTHOR, confirmed ? "CONFIRMED" : "SUBMITTED",
                confirmed ? Timestamp.valueOf(created.plusHours(1)) : null, confirmed, confirmed ? 3 : 1,
                Timestamp.valueOf(created), Timestamp.valueOf(created.plusHours(2)));
    }
}

@SpringBootTest
class MaintenanceRecordReadRoutesDisabledTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping routes;

    @Test
    void applicationStartsWithoutLookupAndDoesNotRegisterReadRoutes() {
        assertThat(routes.getHandlerMethods().keySet())
                .noneMatch(mapping -> mapping.getMethodsCondition().getMethods().contains(RequestMethod.GET)
                        && mapping.getPatternValues().stream().anyMatch(path -> path.equals("/api/maintenance-records")
                                || path.equals("/api/maintenance-records/{record_id}")));
    }
}
