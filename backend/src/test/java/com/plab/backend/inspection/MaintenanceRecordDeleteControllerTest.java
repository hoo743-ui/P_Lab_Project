package com.plab.backend.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "plab.maintenance.read-enabled=true",
        "spring.datasource.url=jdbc:h2:mem:maintenance-delete;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class MaintenanceRecordDeleteControllerTest {

    private static final String LIST = "/api/maintenance-records";
    private static final String DETAIL = LIST + "/{record_id}";
    private static final String CURRENT_TAG = "\"2\"";
    private static final LocalDateTime CLOSES_AT = LocalDateTime.of(2026, 12, 1, 15, 0);
    private static final AtomicLong IDS = new AtomicLong(94_000);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private MaintenanceRecordLookup lookup;

    private long requestId;
    private long equipmentLinkId;
    private long itemId;
    private long judgmentId;
    private long recordId;
    private long authorId;
    private String adminEmail;
    private String authorEmail;

    @BeforeEach
    void fixture() {
        long base = IDS.addAndGet(100);
        long adminId = base + 1;
        authorId = base + 2;
        requestId = base + 3;
        equipmentLinkId = base + 4;
        itemId = base + 5;
        judgmentId = base + 6;
        recordId = base + 7;
        long equipmentId = base + 9;
        adminEmail = insertUser(adminId, "ADMIN");
        authorEmail = insertUser(authorId, "USER");
        jdbc.update("""
                INSERT INTO equipments (equipment_id, equipment_code, equipment_name, created_at, updated_at)
                VALUES (?, ?, 'Pump', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, equipmentId, "MAINT-" + equipmentId);
        jdbc.update("""
                INSERT INTO inspection_requests
                (request_id, session_id, admin_id, status, requested_at, closes_at, created_at, updated_at)
                VALUES (?, ?, ?, 'COMPLETED', TIMESTAMP '2026-12-01 01:00:00', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, requestId, base, adminId, Timestamp.valueOf(CLOSES_AT));
        jdbc.update("""
                INSERT INTO inspection_request_equipments
                (request_equipment_id, request_id, session_id, equipment_id, created_at, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, equipmentLinkId, requestId, base, equipmentId);
        jdbc.update("""
                INSERT INTO inspection_items
                (item_id, request_id, request_equipment_id, judgment_id, checked, created_at, updated_at)
                VALUES (?, ?, ?, ?, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, itemId, requestId, equipmentLinkId, judgmentId);
        when(lookup.findSensorKeyByJudgmentId(judgmentId)).thenReturn(Optional.of("Reservoirs"));
    }

    @ParameterizedTest
    @EnumSource(MaintenanceRecord.Status.class)
    void physicallyDeletesOnlyTheSelectedRecord(MaintenanceRecord.Status recordStatus) throws Exception {
        insertRecord(recordId, recordStatus);
        insertRecord(recordId + 1, MaintenanceRecord.Status.SUBMITTED);

        String tag = mockMvc.perform(get(DETAIL, recordId).with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, CURRENT_TAG))
                .andReturn().getResponse().getHeader(HttpHeaders.ETAG);
        adminDelete(recordId, tag).andExpect(status().isNoContent()).andExpect(content().string(""));

        assertThat(recordCount(recordId)).isZero();
        assertThat(recordCount(recordId + 1)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM inspection_requests WHERE request_id = ?",
                String.class, requestId)).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject("SELECT closes_at FROM inspection_requests WHERE request_id = ?",
                LocalDateTime.class, requestId)).isEqualTo(CLOSES_AT);
        assertThat(jdbc.queryForObject("SELECT checked FROM inspection_items WHERE item_id = ?",
                Boolean.class, itemId)).isTrue();
        assertThat(jdbc.queryForObject("SELECT judgment_id FROM inspection_items WHERE item_id = ?",
                Long.class, itemId)).isEqualTo(judgmentId);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM inspection_request_equipments WHERE request_equipment_id = ?",
                Long.class, equipmentLinkId)).isEqualTo(1);
        mockMvc.perform(get(LIST).param("request_id", Long.toString(requestId)).with(user(authorEmail)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total_elements").value(1))
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].record_id").value(recordId + 1));
        mockMvc.perform(get(DETAIL, recordId).with(user(authorEmail)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("maintenance_record_not_found"));
        adminDelete(recordId, tag).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("maintenance_record_not_found"));
    }

    @Test
    void staleAndInvalidVersionsDoNotDeleteRecord() throws Exception {
        insertRecord(recordId, MaintenanceRecord.Status.SUBMITTED);
        adminDelete(recordId, "\"1\"").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("version_conflict"));
        adminDelete(recordId, null).andExpect(status().isBadRequest());
        for (String tag : List.of("2", "*", "W/\"2\"")) {
            adminDelete(recordId, tag).andExpect(status().isBadRequest());
        }
        assertThat(recordCount(recordId)).isEqualTo(1);
    }

    @Test
    void deletionRequiresAnExistingRecordAdminAndCsrf() throws Exception {
        insertRecord(recordId, MaintenanceRecord.Status.SUBMITTED);
        adminDelete(Long.MAX_VALUE, CURRENT_TAG).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("maintenance_record_not_found"));
        mockMvc.perform(withCsrf(write(recordId, CURRENT_TAG))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));
        mockMvc.perform(withCsrf(write(recordId, CURRENT_TAG)).with(user(authorEmail)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("forbidden"));
        mockMvc.perform(write(recordId, CURRENT_TAG).with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("csrf_invalid"));
        assertThat(recordCount(recordId)).isEqualTo(1);
    }

    private long recordCount(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM maintenance_records WHERE record_id = ?", Long.class, id);
    }

    private void insertRecord(long id, MaintenanceRecord.Status status) {
        jdbc.update("""
                INSERT INTO maintenance_records
                (record_id, item_id, user_id, maintenance_date, part_name, action_description, status,
                 is_edited, version, created_at, updated_at)
                VALUES (?, ?, ?, DATE '2026-12-01', 'Valve', 'Checked pressure', ?, false, 2,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, itemId, authorId, status.name());
    }

    private String insertUser(long id, String role) {
        String email = UUID.randomUUID() + "@example.com";
        jdbc.update("""
                INSERT INTO users (user_id, email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, email, UUID.randomUUID().toString(), role, role);
        return email;
    }

    private ResultActions adminDelete(long id, String tag) throws Exception {
        return mockMvc.perform(withCsrf(write(id, tag)).with(user(adminEmail).roles("ADMIN")));
    }

    private MockHttpServletRequestBuilder write(long id, String tag) {
        var request = delete(DETAIL, id);
        return tag == null ? request : request.header(HttpHeaders.IF_MATCH, tag);
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie csrf = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue());
    }
}
