package com.plab.backend.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@SpringBootTest(properties = {
        "plab.maintenance.read-enabled=true",
        "spring.datasource.url=jdbc:h2:mem:maintenance-update;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class MaintenanceRecordUpdateControllerTest {

    private static final String PATH = "/api/maintenance-records/{record_id}";
    private static final AtomicLong IDS = new AtomicLong(90_000);
    private static final String INITIAL_ETAG = "\"1\"";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private EntityManager entityManager;

    @MockitoSpyBean
    private MaintenanceRecordRepository records;

    @MockitoBean
    private MaintenanceRecordLookup lookup;

    private long recordId;
    private String adminEmail;
    private String fieldEmail;

    @BeforeEach
    void fixture() {
        long base = IDS.addAndGet(100);
        long adminId = base + 1;
        long authorId = base + 2;
        long requestId = base + 3;
        long equipmentId = base + 4;
        long linkId = base + 5;
        long itemId = base + 6;
        long judgmentId = base + 7;
        recordId = base + 8;
        adminEmail = insertUser(adminId, "ADMIN");
        fieldEmail = insertUser(authorId, "USER");

        jdbc.update("""
                INSERT INTO equipments (equipment_id, equipment_code, equipment_name, created_at, updated_at)
                VALUES (?, ?, 'Pump', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, equipmentId, "MAINT-" + equipmentId);
        jdbc.update("""
                INSERT INTO inspection_requests
                (request_id, session_id, admin_id, status, requested_at, closes_at, created_at, updated_at)
                VALUES (?, ?, ?, 'COMPLETED', TIMESTAMP '2000-01-01 00:00:00', TIMESTAMP '2000-01-01 15:00:00',
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, requestId, base, adminId);
        jdbc.update("""
                INSERT INTO inspection_request_equipments
                (request_equipment_id, request_id, session_id, equipment_id, created_at, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, linkId, requestId, base, equipmentId);
        jdbc.update("""
                INSERT INTO inspection_items
                (item_id, request_id, request_equipment_id, judgment_id, checked, created_at, updated_at)
                VALUES (?, ?, ?, ?, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, itemId, requestId, linkId, judgmentId);
        jdbc.update("""
                INSERT INTO maintenance_records
                (record_id, item_id, user_id, maintenance_date, part_name, action_description, status,
                 is_edited, version, created_at, updated_at)
                VALUES (?, ?, ?, DATE '2026-12-04', 'Valve', 'Replaced seal', 'SUBMITTED', false, 1,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, recordId, itemId, authorId);
        when(lookup.findSensorKeyByJudgmentId(judgmentId)).thenReturn(Optional.of("Reservoirs"));
    }

    @ParameterizedTest
    @EnumSource(MaintenanceRecord.Status.class)
    void canEditEitherStatusAfterDeadlineUsingDetailEtag(MaintenanceRecord.Status recordStatus) throws Exception {
        if (recordStatus == MaintenanceRecord.Status.CONFIRMED) {
            jdbc.update("""
                    UPDATE maintenance_records SET status = 'CONFIRMED', confirmed_at = TIMESTAMP '2026-12-05 03:00:00'
                    WHERE record_id = ?
                    """, recordId);
        }
        String tag = mockMvc.perform(get(PATH, recordId).with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, INITIAL_ETAG))
                .andReturn().getResponse().getHeader(HttpHeaders.ETAG);

        update(recordId, tag, Map.of("action_description", "  Checked pressure  "))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"2\""))
                .andExpect(jsonPath("$.data.record_id").value(recordId))
                .andExpect(jsonPath("$.data.version").value(2))
                .andExpect(jsonPath("$.data.is_edited").value(true))
                .andExpect(jsonPath("$.data.updated_at").value(endsWith("Z")))
                .andExpect(jsonPath("$.data.status").value(recordStatus.name()));

        mockMvc.perform(get(PATH, recordId).with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"2\""))
                .andExpect(jsonPath("$.data.maintenance_date").value("2026-12-04"))
                .andExpect(jsonPath("$.data.part_name").value("Valve"))
                .andExpect(jsonPath("$.data.action_description").value("Checked pressure"))
                .andExpect(jsonPath("$.data.status").value(recordStatus.name()))
                .andExpect(jsonPath("$.data.confirmed_at").value(
                        recordStatus == MaintenanceRecord.Status.CONFIRMED ? "2026-12-05T03:00:00Z" : null));
        update(recordId, tag, Map.of("action_description", "Stale update"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("version_conflict"));
        assertThat(storedAction()).isEqualTo("Checked pressure");
    }

    @Test
    void sameValuesPreserveVersionAndEditedFlag() throws Exception {
        update(recordId, INITIAL_ETAG, Map.of("part_name", " Valve "))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, INITIAL_ETAG))
                .andExpect(jsonPath("$.data.is_edited").value(false));
        update(recordId, INITIAL_ETAG, Map.of("part_name", "New valve")).andExpect(status().isOk());
        update(recordId, "\"2\"", Map.of("part_name", "New valve"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"2\""))
                .andExpect(jsonPath("$.data.is_edited").value(true));
        assertThat(storedVersion()).isEqualTo(2);
    }

    @Test
    void concurrentUpdatesUsingTheSameVersionBothReachTheDatabase() throws Exception {
        var bothLoaded = new CyclicBarrier(2);
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            var record = entityManager.find(MaintenanceRecord.class, recordId);
            assertThat(record.getVersion()).isEqualTo(1);
            bothLoaded.await(10, TimeUnit.SECONDS);
            return Optional.of(record);
        }).when(records).findById(eq(recordId));

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> update(recordId, INITIAL_ETAG,
                    Map.of("action_description", "First change")).andReturn());
            var second = executor.submit(() -> update(recordId, INITIAL_ETAG,
                    Map.of("action_description", "Second change")).andReturn());
            var a = first.get(25, TimeUnit.SECONDS);
            var b = second.get(25, TimeUnit.SECONDS);
            assertThat(List.of(a.getResponse().getStatus(), b.getResponse().getStatus()))
                    .containsExactlyInAnyOrder(200, 409);
            boolean firstWon = a.getResponse().getStatus() == 200;
            MvcResult winner = firstWon ? a : b;
            MvcResult loser = firstWon ? b : a;
            assertThat(winner.getResponse().getHeader(HttpHeaders.ETAG)).isEqualTo("\"2\"");
            assertThat(mapper.readTree(loser.getResponse().getContentAsByteArray())
                    .at("/error/code").asText()).isEqualTo("version_conflict");
            assertThat(storedAction()).isEqualTo(firstWon ? "First change" : "Second change");
            assertThat(storedVersion()).isEqualTo(2);
        }
    }

    @Test
    void rejectsMissingAndInvalidTagsAndInvalidBody() throws Exception {
        var valid = Map.of("part_name", "Valve");
        update(recordId, null, valid).andExpect(status().isBadRequest());
        for (String invalid : List.of("1", "*", "W/\"1\"", "\"1\", \"2\"", "\"2147483648\"")) {
            update(recordId, invalid, valid).andExpect(status().isBadRequest());
        }
        for (Map<String, ?> invalid : List.of(Map.<String, Object>of(), Map.of("part_name", "  "),
                Map.of("part_name", "x".repeat(101)), Map.of("action_description", "x".repeat(2001)),
                Map.of("maintenance_date", "2026-02-30"), Map.of("status", "CONFIRMED"))) {
            update(recordId, INITIAL_ETAG, invalid).andExpect(status().isBadRequest());
        }
        assertThat(storedVersion()).isEqualTo(1);
    }

    @Test
    void missingRecordsAndUnauthorizedRequestsAreRejected() throws Exception {
        var body = Map.of("part_name", "Valve");
        update(Long.MAX_VALUE, INITIAL_ETAG, body).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("maintenance_record_not_found"));
        mockMvc.perform(withCsrf(write(recordId, INITIAL_ETAG, body))).andExpect(status().isUnauthorized());
        mockMvc.perform(withCsrf(write(recordId, INITIAL_ETAG, body)).with(user(fieldEmail)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("forbidden"));
        mockMvc.perform(write(recordId, INITIAL_ETAG, body).with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("csrf_invalid"));
        assertThat(storedVersion()).isEqualTo(1);
    }

    private String insertUser(long id, String role) {
        String email = UUID.randomUUID() + "@example.com";
        jdbc.update("""
                INSERT INTO users (user_id, email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, email, UUID.randomUUID().toString(), role, role);
        return email;
    }

    private String storedAction() {
        return jdbc.queryForObject("SELECT action_description FROM maintenance_records WHERE record_id = ?",
                String.class, recordId);
    }

    private int storedVersion() {
        return jdbc.queryForObject("SELECT version FROM maintenance_records WHERE record_id = ?",
                Integer.class, recordId);
    }

    private ResultActions update(long id, String tag, Map<String, ?> body) throws Exception {
        return mockMvc.perform(withCsrf(write(id, tag, body)).with(user(adminEmail).roles("ADMIN")));
    }

    private MockHttpServletRequestBuilder write(long id, String tag, Map<String, ?> body) throws Exception {
        var request = patch(PATH, id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body));
        return tag == null ? request : request.header(HttpHeaders.IF_MATCH, tag);
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie cookie = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue());
    }
}
