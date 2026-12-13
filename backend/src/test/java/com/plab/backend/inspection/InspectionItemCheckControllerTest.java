package com.plab.backend.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plab.backend.inspection.InspectionRequestLookup.JudgmentContext;
import jakarta.servlet.http.Cookie;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest(properties = "plab.inspection.check-enabled=true")
@AutoConfigureMockMvc
@Transactional
class InspectionItemCheckControllerTest {

    private static final String REQUESTS = "/api/inspection-requests";
    private static final String PATH = REQUESTS + "/{request}/items/{item}/check";
    private static final long REQUEST = 60_101;
    private static final long OTHER_REQUEST = 60_102;
    private static final long ITEM = 60_201;
    private static final long JUDGMENT = 60_301;
    private static final long LINK = 60_401;
    private static final long SESSION = 60_501;
    private static final long EQUIPMENT = 60_601;
    private static final long FIELD_USER = 60_701;
    private static final long ADMIN = 60_702;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private InspectionRequestRepository requests;

    @MockitoBean
    private InspectionRequestLookup lookup;

    private String fieldEmail;
    private String adminEmail;

    @BeforeEach
    void prepareData() {
        fieldEmail = insertUser(FIELD_USER, "USER", "Field employee");
        adminEmail = insertUser(ADMIN, "ADMIN", "Administrator");
        insertRequest(REQUEST, SESSION);
        insertRequest(OTHER_REQUEST, SESSION + 1);
        jdbc.update("""
                INSERT INTO inspection_request_equipments
                (request_equipment_id, request_id, session_id, equipment_id, created_at, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, LINK, REQUEST, SESSION, EQUIPMENT);
        insertItem(ITEM, JUDGMENT);
        insertItem(ITEM + 1, JUDGMENT + 1);
    }

    @Test
    void savesAndCancelsCheckEvenWhenReadRoutesAreDisabled() throws Exception {
        provideSensorKey();
        mockMvc.perform(get(REQUESTS).with(user(fieldEmail))).andExpect(status().isNotFound());
        mockMvc.perform(get(REQUESTS + "/{id}", REQUEST).with(user(fieldEmail))).andExpect(status().isNotFound());

        mockMvc.perform(withCsrf(check(REQUEST, ITEM, "{\"checked\":true}")).with(user(fieldEmail)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.request_id").value(REQUEST))
                .andExpect(jsonPath("$.data.item_id").value(ITEM))
                .andExpect(jsonPath("$.data.sensor").value("Reservoirs"))
                .andExpect(jsonPath("$.data.checked").value(true))
                .andExpect(jsonPath("$.data.checked_at").value(endsWith("Z")))
                .andExpect(jsonPath("$.data.checked_by.id").value(FIELD_USER))
                .andExpect(jsonPath("$.data.checked_by.name").value("Field employee"))
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.data.checked_item_count").value(1))
                .andExpect(jsonPath("$.data.total_item_count").value(2))
                .andExpect(jsonPath("$.data.can_write_maintenance").value(true));
        assertThat(checked()).isTrue();
        assertThat(requests.findById(REQUEST).orElseThrow().getStatus()).isEqualTo(InspectionRequest.Status.IN_PROGRESS);

        mockMvc.perform(withCsrf(check(REQUEST, ITEM, "{\"checked\":false}")).with(user(fieldEmail)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sensor").value("Reservoirs"))
                .andExpect(jsonPath("$.data.checked").value(false))
                .andExpect(jsonPath("$.data.checked_at").value((Object) null))
                .andExpect(jsonPath("$.data.checked_by").value((Object) null))
                .andExpect(jsonPath("$.data.status").value("PENDING_CHECK"))
                .andExpect(jsonPath("$.data.checked_item_count").value(0))
                .andExpect(jsonPath("$.data.total_item_count").value(2))
                .andExpect(jsonPath("$.data.can_write_maintenance").value(false));
        assertThat(checked()).isFalse();
        assertThat(jdbc.queryForObject("SELECT checked_by FROM inspection_items WHERE item_id = ?", Long.class, ITEM))
                .isNull();
        assertThat(requests.findById(REQUEST).orElseThrow().getStatus()).isEqualTo(InspectionRequest.Status.PENDING_CHECK);
    }

    @Test
    void itemFromDifferentRequestReturns404() throws Exception {
        mockMvc.perform(withCsrf(check(OTHER_REQUEST, ITEM, "{\"checked\":true}")).with(user(fieldEmail)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("inspection_item_not_found"));
        assertThat(checked()).isFalse();
        verifyNoInteractions(lookup);
    }

    @Test
    void passedDeadlineAndCompletedStatusBothRejectChanges() throws Exception {
        jdbc.update("UPDATE inspection_requests SET closes_at = ? WHERE request_id = ?",
                Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1)), REQUEST);
        expectCompleted();
        jdbc.update("UPDATE inspection_requests SET status = 'COMPLETED', closes_at = ? WHERE request_id = ?",
                Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC).plusHours(1)), REQUEST);
        expectCompleted();
        assertThat(checked()).isFalse();
        verifyNoInteractions(lookup);
    }

    @Test
    void maintenanceRecordPreventsCancellingCheck() throws Exception {
        jdbc.update("UPDATE inspection_items SET checked = true, checked_by = ?, checked_at = CURRENT_TIMESTAMP WHERE item_id = ?",
                FIELD_USER, ITEM);
        jdbc.update("UPDATE inspection_requests SET status = 'IN_PROGRESS' WHERE request_id = ?", REQUEST);
        jdbc.update("""
                INSERT INTO maintenance_records
                (item_id, user_id, maintenance_date, part_name, action_description, status,
                 is_edited, version, created_at, updated_at)
                VALUES (?, ?, CURRENT_DATE, 'Valve', 'Checked', 'SUBMITTED', false, 1,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, ITEM, FIELD_USER);
        mockMvc.perform(withCsrf(check(REQUEST, ITEM, "{\"checked\":false}")).with(user(fieldEmail)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("inspection_check_locked"));
        assertThat(checked()).isTrue();
        verifyNoInteractions(lookup);
    }

    @Test
    void permissionsAndCsrfAreRequired() throws Exception {
        mockMvc.perform(withCsrf(check(REQUEST, ITEM, "{\"checked\":true}")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));
        mockMvc.perform(withCsrf(check(REQUEST, ITEM, "{\"checked\":true}")).with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));
        mockMvc.perform(check(REQUEST, ITEM, "{\"checked\":true}").with(user(fieldEmail)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("csrf_invalid"));
        assertThat(checked()).isFalse();
        verifyNoInteractions(lookup);
    }

    @Test
    void checkedMustBeABooleanAndContentTypeMustBeJson() throws Exception {
        for (String invalid : List.of("{}", "{\"checked\":null}", "{\"checked\":\"true\"}", "{\"checked\":1}")) {
            mockMvc.perform(withCsrf(check(REQUEST, ITEM, invalid)).with(user(fieldEmail)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("invalid_input"));
        }
        mockMvc.perform(withCsrf(check(REQUEST, ITEM, "checked=true").contentType(MediaType.TEXT_PLAIN))
                        .with(user(fieldEmail)))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error.code").value("unsupported_media_type"));
        verifyNoInteractions(lookup);
    }

    private void expectCompleted() throws Exception {
        mockMvc.perform(withCsrf(check(REQUEST, ITEM, "{\"checked\":true}")).with(user(fieldEmail)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("inspection_request_completed"));
    }

    private void provideSensorKey() {
        when(lookup.findByJudgmentIds(List.of(JUDGMENT))).thenReturn(Map.of(
                JUDGMENT, new JudgmentContext(SESSION, EQUIPMENT, "Reservoirs", null, null)));
    }

    private boolean checked() {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT checked FROM inspection_items WHERE item_id = ?", Boolean.class, ITEM));
    }

    private String insertUser(long id, String role, String name) {
        String email = UUID.randomUUID() + "@example.com";
        jdbc.update("""
                INSERT INTO users (user_id, email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, email, UUID.randomUUID().toString(), name, role);
        return email;
    }

    private void insertRequest(long id, long session) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO inspection_requests
                (request_id, session_id, admin_id, status, requested_at, closes_at, created_at, updated_at)
                VALUES (?, ?, ?, 'PENDING_CHECK', ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, session, ADMIN, Timestamp.valueOf(now), Timestamp.valueOf(now.plusHours(1)));
    }

    private void insertItem(long id, long judgmentId) {
        jdbc.update("""
                INSERT INTO inspection_items
                (item_id, request_id, request_equipment_id, judgment_id, checked, created_at, updated_at)
                VALUES (?, ?, ?, ?, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, REQUEST, LINK, judgmentId);
    }

    private MockHttpServletRequestBuilder check(long request, long item, String json) {
        return put(PATH, request, item).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie cookie = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue());
    }
}

@SpringBootTest
class InspectionItemCheckRouteDisabledTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping routes;

    @Test
    void applicationStartsWithoutLookupAndDoesNotRegisterCheckRoute() {
        assertThat(routes.getHandlerMethods().keySet())
                .noneMatch(mapping -> mapping.getPatternValues().stream()
                        .anyMatch(path -> path.endsWith("/items/{item_id}/check")));
    }
}
