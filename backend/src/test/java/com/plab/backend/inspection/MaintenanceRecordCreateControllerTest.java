package com.plab.backend.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest(properties = {
        "plab.maintenance.create-enabled=true",
        "spring.datasource.url=jdbc:h2:mem:maintenance-create;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class MaintenanceRecordCreateControllerTest {

    private static final String PATH = "/api/maintenance-records";
    private static final AtomicLong IDS = new AtomicLong(80_000);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private MaintenanceRecordLookup lookup;

    private long requestId;
    private long itemId;
    private long equipmentId;
    private long judgmentId;
    private long actorId;
    private String actorEmail;
    private String adminEmail;

    @BeforeEach
    void prepareFixture() {
        long base = IDS.addAndGet(100);
        requestId = base + 1;
        itemId = base + 2;
        equipmentId = base + 3;
        judgmentId = base + 4;
        actorId = base + 5;
        long adminId = base + 6;
        long linkId = base + 7;
        long sessionId = base + 8;
        actorEmail = insertUser(actorId, "USER");
        adminEmail = insertUser(adminId, "ADMIN");
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO inspection_requests
                (request_id, session_id, admin_id, status, requested_at, closes_at, created_at, updated_at)
                VALUES (?, ?, ?, 'IN_PROGRESS', ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, requestId, sessionId, adminId, Timestamp.valueOf(now), Timestamp.valueOf(now.plusHours(1)));
        jdbc.update("""
                INSERT INTO inspection_request_equipments
                (request_equipment_id, request_id, session_id, equipment_id, created_at, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, linkId, requestId, sessionId, equipmentId);
        jdbc.update("""
                INSERT INTO inspection_items
                (item_id, request_id, request_equipment_id, judgment_id, checked, checked_by, checked_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, true, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, itemId, requestId, linkId, judgmentId, actorId);
    }

    @Test
    void createsSubmittedRecordWithSensorAndAllowsAdditionalRecords() throws Exception {
        when(lookup.findSensorKeyByJudgmentId(judgmentId)).thenReturn(Optional.of("Reservoirs"));

        create(body(itemId, "2026-12-04", "  Outlet valve  ", "  Replaced valve  "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.record_id").isNumber())
                .andExpect(jsonPath("$.data.request_id").value(requestId))
                .andExpect(jsonPath("$.data.inspection_item_id").value(itemId))
                .andExpect(jsonPath("$.data.equipment_id").value(equipmentId))
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.created_at").value(endsWith("Z")))
                .andExpect(jsonPath("$.data.sensor").value("Reservoirs"));
        var stored = jdbc.queryForMap("""
                SELECT user_id, part_name, action_description, version FROM maintenance_records WHERE item_id = ?
                """, itemId);
        assertThat(stored).containsEntry("USER_ID", actorId)
                .containsEntry("PART_NAME", "Outlet valve")
                .containsEntry("ACTION_DESCRIPTION", "Replaced valve")
                .containsEntry("VERSION", 1);

        create(body(itemId, "2026-12-04", "gasket", "Verified"))
                .andExpect(status().isCreated());
        assertThat(recordCount()).isEqualTo(2);
    }

    @Test
    void uncheckedItemIsRejected() throws Exception {
        jdbc.update("UPDATE inspection_items SET checked = false WHERE item_id = ?", itemId);
        create(validBody()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("equipment_check_incomplete"));
        assertThat(recordCount()).isZero();
        verifyNoInteractions(lookup);
    }

    @Test
    void expiredDeadlineAndCompletedStatusAreRejected() throws Exception {
        jdbc.update("UPDATE inspection_requests SET closes_at = ? WHERE request_id = ?",
                Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1)), requestId);
        create(validBody()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("inspection_request_completed"));

        jdbc.update("UPDATE inspection_requests SET status = 'COMPLETED', closes_at = ? WHERE request_id = ?",
                Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC).plusHours(1)), requestId);
        create(validBody()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("inspection_request_completed"));
        assertThat(recordCount()).isZero();
        verifyNoInteractions(lookup);
    }

    @Test
    void missingItemReturnsNotFound() throws Exception {
        create(body(Long.MAX_VALUE, "2026-12-04", "valve", "Checked"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("inspection_item_not_found"));
        verifyNoInteractions(lookup);
    }

    @Test
    void permissionAndCsrfAreRequired() throws Exception {
        mockMvc.perform(withCsrf(write(validBody()))).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));
        mockMvc.perform(withCsrf(write(validBody())).with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));
        mockMvc.perform(write(validBody()).with(user(actorEmail)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("csrf_invalid"));
        assertThat(recordCount()).isZero();
        verifyNoInteractions(lookup);
    }

    @Test
    void validatesRequiredFieldsDateAndTrimmedLengthBoundaries() throws Exception {
        for (Map<String, ?> invalid : List.of(
                Map.<String, Object>of(),
                Map.<String, Object>of("inspection_item_id", "12", "maintenance_date", "2026-12-04",
                        "part_name", "Valve", "action_description", "Checked"),
                body(itemId, "2026-2-03", "valve", "Checked"),
                body(itemId, "2026-02-30", "valve", "Checked"),
                body(itemId, "2026-12-04", "  ", "Checked"),
                body(itemId, "2026-12-04", "x".repeat(101), "Checked"),
                body(itemId, "2026-12-04", "valve", "x".repeat(2001)))) {
            create(invalid).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("invalid_input"));
        }
        assertThat(recordCount()).isZero();
        verifyNoInteractions(lookup);
        when(lookup.findSensorKeyByJudgmentId(judgmentId)).thenReturn(Optional.of("Reservoirs"));
        create(body(itemId, "2026-12-04", " " + "x".repeat(100) + " ", " " + "x".repeat(2000) + " "))
                .andExpect(status().isCreated());
        assertThat(recordCount()).isEqualTo(1);
    }

    private String insertUser(long id, String role) {
        String email = UUID.randomUUID() + "@example.com";
        jdbc.update("""
                INSERT INTO users (user_id, email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, email, UUID.randomUUID().toString(), role, role);
        return email;
    }

    private long recordCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM maintenance_records WHERE item_id = ?", Long.class, itemId);
    }

    private Map<String, Object> validBody() {
        return body(itemId, "2026-12-04", "valve", "Checked");
    }

    private Map<String, Object> body(long id, String date, String part, String action) {
        return Map.of("inspection_item_id", id, "maintenance_date", date, "part_name", part,
                "action_description", action);
    }

    private ResultActions create(Map<String, ?> body) throws Exception {
        return mockMvc.perform(withCsrf(write(body)).with(user(actorEmail)));
    }

    private MockHttpServletRequestBuilder write(Map<String, ?> body) throws Exception {
        return post(PATH).contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(body));
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie cookie = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue());
    }
}

@SpringBootTest
class MaintenanceRecordCreateRouteDisabledTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping routes;

    @Test
    void applicationStartsWithoutLookupAndDoesNotRegisterCreateRoute() {
        assertThat(routes.getHandlerMethods().keySet())
                .noneMatch(mapping -> mapping.getPatternValues().contains("/api/maintenance-records"));
    }
}
