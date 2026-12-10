package com.plab.backend.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:maintenance-confirm;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class MaintenanceRecordConfirmationControllerTest {

    private static final String RECORD_PATH = "/api/maintenance-records/{record_id}";
    private static final String CONFIRM_PATH = RECORD_PATH + "/confirmation";
    private static final String INITIAL_TAG = "\"1\"";
    private static final AtomicLong IDS = new AtomicLong(92_000);
    private static final LocalDateTime DEADLINE = LocalDateTime.of(2000, 1, 1, 15, 0);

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

    private long requestId;
    private long recordId;
    private long adminId;
    private String adminEmail;
    private String fieldEmail;

    @BeforeEach
    void fixture() {
        long base = IDS.addAndGet(100);
        adminId = base + 1;
        long authorId = base + 2;
        requestId = base + 3;
        recordId = base + 4;
        long itemId = base + 5;
        adminEmail = insertUser(adminId, "ADMIN", "Confirming administrator");
        fieldEmail = insertUser(authorId, "USER", "Field author");
        jdbc.update("""
                INSERT INTO inspection_requests
                (request_id, session_id, admin_id, status, requested_at, closes_at, created_at, updated_at)
                VALUES (?, ?, ?, 'COMPLETED', TIMESTAMP '2000-01-01 00:00:00', ?,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, requestId, base, adminId, DEADLINE);
        jdbc.update("""
                INSERT INTO inspection_items
                (item_id, request_id, request_equipment_id, judgment_id, checked, created_at, updated_at)
                VALUES (?, ?, ?, ?, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, itemId, requestId, base + 6, base + 7);
        jdbc.update("""
                INSERT INTO maintenance_records
                (record_id, item_id, user_id, maintenance_date, part_name, action_description, status,
                 is_edited, version, created_at, updated_at)
                VALUES (?, ?, ?, DATE '2026-12-04', 'Valve', 'Replaced seal', 'SUBMITTED', false, 1,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, recordId, itemId, authorId);
    }

    @Test
    void adminConfirmsAfterDeadlineAndKeepsParentRequestUnchanged() throws Exception {
        confirm(recordId, INITIAL_TAG)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.record_id").value(recordId))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.confirmed_by.id").value(adminId))
                .andExpect(jsonPath("$.data.confirmed_by.name").value("Confirming administrator"))
                .andExpect(jsonPath("$.data.confirmed_at").value(endsWith("Z")))
                .andExpect(jsonPath("$.data.version").value(2));

        var record = records.findById(recordId).orElseThrow();
        assertThat(record.getStatus()).isEqualTo(MaintenanceRecord.Status.CONFIRMED);
        assertThat(record.getConfirmedById()).isEqualTo(adminId);
        assertThat(record.getConfirmedAt()).isNotNull();
        assertThat(record.getVersion()).isEqualTo(2);
        assertThat(record.isEdited()).isFalse();
        assertThat(jdbc.queryForObject("SELECT status FROM inspection_requests WHERE request_id = ?",
                String.class, requestId)).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject("SELECT closes_at FROM inspection_requests WHERE request_id = ?",
                LocalDateTime.class, requestId)).isEqualTo(DEADLINE);
    }

    @Test
    void repeatedConfirmationRejectsCurrentAndStaleVersionsWithoutMutatingRecord() throws Exception {
        confirm(recordId, INITIAL_TAG).andExpect(status().isOk());
        var before = records.findById(recordId).orElseThrow();

        confirm(recordId, "\"2\"").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("invalid_record_status"));
        confirm(recordId, INITIAL_TAG).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("version_conflict"));

        var after = records.findById(recordId).orElseThrow();
        assertThat(after.getVersion()).isEqualTo(before.getVersion());
        assertThat(after.getConfirmedAt()).isEqualTo(before.getConfirmedAt());
        assertThat(after.getConfirmedById()).isEqualTo(before.getConfirmedById());
    }

    @Test
    void rejectsInvalidHeaderMissingRecordAndUnauthorizedRequests() throws Exception {
        confirm(recordId, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("invalid_input"));
        for (String invalid : List.of("1", "*", "W/\"1\"", "\"1\", \"2\"", "\"2147483648\"")) {
            confirm(recordId, invalid).andExpect(status().isBadRequest());
        }
        confirm(Long.MAX_VALUE, INITIAL_TAG).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("maintenance_record_not_found"));
        mockMvc.perform(withCsrf(confirmation(recordId, INITIAL_TAG)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));
        mockMvc.perform(withCsrf(confirmation(recordId, INITIAL_TAG)).with(user(fieldEmail)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));
        mockMvc.perform(confirmation(recordId, INITIAL_TAG).with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("csrf_invalid"));
        assertThat(records.findById(recordId).orElseThrow().getVersion()).isEqualTo(1);
    }

    @Test
    void patchAndConfirmationCompetingForTheSameVersionDoNotOverwriteEachOther() throws Exception {
        CyclicBarrier bothLoaded = new CyclicBarrier(2);
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            var loaded = entityManager.find(MaintenanceRecord.class, recordId);
            assertThat(loaded.getVersion()).isEqualTo(1);
            bothLoaded.await(10, TimeUnit.SECONDS);
            return Optional.of(loaded);
        }).when(records).findById(eq(recordId));

        try (var executor = Executors.newFixedThreadPool(2)) {
            var patchFuture = executor.submit(() -> mockMvc.perform(withCsrf(patch(RECORD_PATH, recordId)
                            .header(HttpHeaders.IF_MATCH, INITIAL_TAG).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"action_description\":\"Checked pressure\"}"))
                            .with(user(adminEmail).roles("ADMIN"))).andReturn());
            var confirmFuture = executor.submit(() -> confirm(recordId, INITIAL_TAG).andReturn());
            MvcResult patchResult = patchFuture.get(25, TimeUnit.SECONDS);
            MvcResult confirmResult = confirmFuture.get(25, TimeUnit.SECONDS);
            assertThat(List.of(patchResult.getResponse().getStatus(), confirmResult.getResponse().getStatus()))
                    .containsExactlyInAnyOrder(200, 409);

            boolean patchWon = patchResult.getResponse().getStatus() == 200;
            MvcResult loser = patchWon ? confirmResult : patchResult;
            MvcResult winner = patchWon ? patchResult : confirmResult;
            assertThat(mapper.readTree(loser.getResponse().getContentAsByteArray()).at("/error/code").asText())
                    .isEqualTo("version_conflict");
            assertThat(mapper.readTree(winner.getResponse().getContentAsByteArray()).at("/data/version").asInt())
                    .isEqualTo(2);
            var saved = jdbc.queryForMap("""
                    SELECT action_description, status, confirmed_by, version FROM maintenance_records WHERE record_id = ?
                    """, recordId);
            assertThat(saved).containsEntry("ACTION_DESCRIPTION", patchWon ? "Checked pressure" : "Replaced seal")
                    .containsEntry("STATUS", patchWon ? "SUBMITTED" : "CONFIRMED")
                    .containsEntry("CONFIRMED_BY", patchWon ? null : adminId)
                    .containsEntry("VERSION", 2);
        }
    }

    private ResultActions confirm(long id, String tag) throws Exception {
        return mockMvc.perform(withCsrf(confirmation(id, tag)).with(user(adminEmail).roles("ADMIN")));
    }

    private MockHttpServletRequestBuilder confirmation(long id, String tag) {
        var request = post(CONFIRM_PATH, id);
        return tag == null ? request : request.header(HttpHeaders.IF_MATCH, tag);
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie cookie = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue());
    }

    private String insertUser(long id, String role, String name) {
        String email = UUID.randomUUID() + "@example.com";
        jdbc.update("""
                INSERT INTO users (user_id, email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, email, UUID.randomUUID().toString(), name, role);
        return email;
    }
}
