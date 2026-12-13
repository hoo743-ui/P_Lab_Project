package com.plab.backend.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "plab.inspection.create-enabled=true",
        "plab.inspection.read-enabled=true",
        "plab.inspection.check-enabled=true"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "MIGRATION_TEST_DB_URL", matches = ".+")
class InspectionAnalysisMySqlIntegrationTest {

    private static final long ANALYSIS = 91_000;
    private static final long FIELD_USER = 91_001;
    private static final long ADMIN = 91_002;
    private static final long EQUIPMENT = 91_003;
    private static final long SELECTED = 91_010;
    private static final long UNSELECTED = 91_011;
    private static final long OTHER = 91_012;
    private static final long OTHER_ANALYSIS = 91_020;
    private static final String ROUTE = "/api/inspection-requests";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;

    @DynamicPropertySource
    static void mysql(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("MIGRATION_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("MIGRATION_TEST_DB_USER"));
        registry.add("spring.datasource.password", () -> System.getenv("MIGRATION_TEST_DB_PASSWORD"));
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Test
    void createsListsReadsAndChecksUsingStoredAnalysisAndJudgments() throws Exception {
        insertUser(FIELD_USER, "USER");
        insertUser(ADMIN, "ADMIN");
        jdbc.update("insert into equipments(equipment_id,equipment_code,equipment_name) values(?,?,?)",
                EQUIPMENT, "INSPECTION-91", "Inspection fixture");
        insertAnalysis(ANALYSIS, LocalDate.of(2026, 11, 1));
        insertAnalysis(OTHER_ANALYSIS, LocalDate.of(2026, 11, 2));
        insertJudgment(ANALYSIS, SELECTED, "TP2", "NORMAL");
        insertJudgment(ANALYSIS, UNSELECTED, "TP3", "ACTUAL_ANOMALY");
        insertJudgment(OTHER_ANALYSIS, OTHER, "TP2", "NORMAL");

        mvc.perform(create(ANALYSIS, OTHER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("invalid_input"));

        var created = mvc.perform(create(ANALYSIS, SELECTED))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.items[0].sensor").value("TP2"))
                .andReturn();
        var data = json.readTree(created.getResponse().getContentAsByteArray()).path("data");
        long requestId = data.path("request_id").asLong();
        long itemId = data.path("items").get(0).path("item_id").asLong();

        mvc.perform(create(ANALYSIS, UNSELECTED))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("inspection_already_requested"));
        assertThat(jdbc.queryForObject("select count(*) from inspection_requests where session_id=?",
                Long.class, ANALYSIS)).isEqualTo(1);

        mvc.perform(get(ROUTE).with(user(email(FIELD_USER)).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].request_id").value(requestId))
                .andExpect(jsonPath("$.data.items[0].sensors[0]").value("TP2"));
        mvc.perform(get(ROUTE + "/{id}", requestId).with(user(email(ADMIN)).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].equipment_id").value(EQUIPMENT))
                .andExpect(jsonPath("$.data.items[0].sensor").value("TP2"))
                .andExpect(jsonPath("$.data.items[0].health_score").value(82.5))
                .andExpect(jsonPath("$.data.items[0].condition").value("WARNING"));

        mvc.perform(withCsrf(put(ROUTE + "/{request}/items/{item}/check", requestId, itemId)
                        .contentType("application/json").content("{\"checked\":true}"))
                        .with(user(email(FIELD_USER)).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sensor").value("TP2"))
                .andExpect(jsonPath("$.data.checked").value(true));
        assertThat(jdbc.queryForObject("select checked from inspection_items where item_id=?",
                Boolean.class, itemId)).isTrue();
    }

    private MockHttpServletRequestBuilder create(long analysisId, long judgmentId) throws Exception {
        return withCsrf(post(ROUTE).contentType("application/json").content(json.writeValueAsBytes(
                Map.of("analysis_id", analysisId, "judgment_ids", new long[]{judgmentId}))))
                .with(user(email(ADMIN)).roles("ADMIN"));
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        var cookie = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue());
    }

    private void insertUser(long id, String role) {
        jdbc.update("insert into users(user_id,email,password,name,role) values(?,?,?,?,?)",
                id, email(id), UUID.randomUUID().toString(), role, role);
    }

    private static String email(long id) {
        return "inspection-integration-" + id + "@example.test";
    }

    private void insertAnalysis(long id, LocalDate date) {
        jdbc.update("""
                insert into analysis_sessions(session_id,user_id,data_date,status,submitted_by,submitted_at)
                values(?,?,?,'SUBMITTED',?,UTC_TIMESTAMP())
                """, id, FIELD_USER, date, FIELD_USER);
        jdbc.update("""
                insert into uploaded_files
                    (file_id,session_id,equipment_id,original_name,file_path,file_size,uploaded_by,validation_status)
                values(?,?,?,'fixture','fixture',1,?,'VALID')
                """, id, id, EQUIPMENT, FIELD_USER);
        jdbc.update("""
                insert into analysis_results(result_id,session_id,equipment_id,file_id,status,health_index,risk_level)
                values(?,?,?,?,'COMPLETED',82.5,'WARNING')
                """, id, id, EQUIPMENT, id);
    }

    private void insertJudgment(long resultId, long id, String sensorKey, String decision) {
        jdbc.update("insert into sensor_results(sensor_result_id,result_id,sensor_name,ai_status) values(?,?,?,'normal')",
                id, resultId, sensorKey);
        jdbc.update("""
                insert into judgments(judgment_id,sensor_result_id,judged_by,judgment,judged_at)
                values(?,?,?,?,UTC_TIMESTAMP())
                """, id, id, FIELD_USER, decision);
    }
}
