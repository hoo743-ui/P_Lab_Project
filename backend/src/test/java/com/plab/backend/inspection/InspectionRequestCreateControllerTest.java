package com.plab.backend.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.plab.backend.inspection.InspectionRequestCreationLookup.AnalysisSubmission;
import com.plab.backend.inspection.InspectionRequestCreationLookup.Decision;
import com.plab.backend.inspection.InspectionRequestCreationLookup.JudgmentTarget;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest(properties = {
        "plab.inspection.create-enabled=true",
        "spring.datasource.url=jdbc:h2:mem:inspection-create;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class InspectionRequestCreateControllerTest {

    private static final String PATH = "/api/inspection-requests";
    private static final AtomicLong FIXTURES = new AtomicLong(70_000);
    private static final String MYSQL_URL = System.getenv("INSPECTION_CREATE_MYSQL_URL");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private InspectionRequestCreationLookup lookup;

    @MockitoSpyBean
    private InspectionRequestEquipmentRepository equipmentRepository;

    private long base;
    private long analysis;
    private long equipmentA;
    private long equipmentB;
    private long normal;
    private long anomaly;
    private long otherEquipment;
    private String admin;
    private String fieldUser;

    @DynamicPropertySource
    static void mysqlWhenProvided(DynamicPropertyRegistry registry) {
        if (MYSQL_URL != null && !MYSQL_URL.isBlank()) {
            registry.add("spring.datasource.url", () -> MYSQL_URL);
            registry.add("spring.datasource.username", () -> System.getenv("INSPECTION_CREATE_MYSQL_USER"));
            registry.add("spring.datasource.password", () -> System.getenv("INSPECTION_CREATE_MYSQL_PASSWORD"));
            registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
            registry.add("spring.flyway.enabled", () -> "true");
            registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        }
    }

    @BeforeEach
    void prepareFixture() {
        base = FIXTURES.addAndGet(100);
        analysis = base + 1;
        equipmentA = base + 2;
        equipmentB = base + 3;
        normal = base + 4;
        anomaly = base + 5;
        otherEquipment = base + 6;
        long adminId = base + 7;
        admin = insertUser(adminId, "ADMIN");
        fieldUser = insertUser(base + 8, "USER");
        insertEquipment(equipmentA);
        insertEquipment(equipmentB);
        if (MYSQL_URL != null && !MYSQL_URL.isBlank()) {
            insertAnalysisFixture(adminId);
        }
        when(lookup.findAnalysis(analysis)).thenReturn(Optional.of(new AnalysisSubmission(true)));
        when(lookup.findJudgments(any())).thenReturn(Map.of(
                normal, new JudgmentTarget(analysis, equipmentA, "Reservoirs", Decision.NORMAL),
                anomaly, new JudgmentTarget(analysis, equipmentA, "TP2", Decision.ACTUAL_ANOMALY),
                otherEquipment, new JudgmentTarget(analysis, equipmentB, "Outlet", Decision.NORMAL)));
    }

    @Test
    void createsNormalAndAnomalyItemsForOneEquipment() throws Exception {
        create(normal, anomaly)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.request_id").isNumber())
                .andExpect(jsonPath("$.data.analysis_id").value(analysis))
                .andExpect(jsonPath("$.data.status").value("PENDING_CHECK"))
                .andExpect(jsonPath("$.data.created_at").value(endsWith("Z")))
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].judgment_id").value(normal))
                .andExpect(jsonPath("$.data.items[0].equipment_id").value(equipmentA))
                .andExpect(jsonPath("$.data.items[0].sensor").value("Reservoirs"))
                .andExpect(jsonPath("$.data.items[0].checked").value(false))
                .andExpect(jsonPath("$.data.items[1].judgment_id").value(anomaly))
                .andExpect(jsonPath("$.data.items[1].sensor").value("TP2"));
        assertRowCounts(1, 1, 2);
    }

    @Test
    void mixedExistingAndNewEquipmentIsRejectedWithoutAnyNewRows() throws Exception {
        create(normal).andExpect(status().isCreated());
        create(otherEquipment, anomaly)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("inspection_already_requested"));

        assertRowCounts(1, 1, 1);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM inspection_request_equipments WHERE session_id = ? AND equipment_id = ?
                """, Long.class, analysis, equipmentB)).isZero();
        create(otherEquipment).andExpect(status().isCreated());
        assertRowCounts(2, 2, 2);
    }

    @Test
    void concurrentRequestsThatBothPassPrecheckLeaveOneCommittedRequest() throws Exception {
        CyclicBarrier passedPrecheck = new CyclicBarrier(2);
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            long existing = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM inspection_request_equipments WHERE session_id = ? AND equipment_id = ?
                    """, Long.class, analysis, equipmentA);
            passedPrecheck.await(10, TimeUnit.SECONDS);
            return existing > 0;
        }).when(equipmentRepository).existsBySessionIdAndEquipmentIdIn(eq(analysis), eq(List.of(equipmentA)));

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> create(normal).andReturn());
            var second = executor.submit(() -> create(anomaly).andReturn());
            var resultA = first.get(25, TimeUnit.SECONDS);
            var resultB = second.get(25, TimeUnit.SECONDS);
            assertThat(List.of(resultA.getResponse().getStatus(), resultB.getResponse().getStatus()))
                    .containsExactlyInAnyOrder(201, 409);
            MvcResult rejected = resultA.getResponse().getStatus() == 409 ? resultA : resultB;
            assertThat(objectMapper.readTree(rejected.getResponse().getContentAsByteArray())
                    .at("/error/code").asText()).isEqualTo("inspection_already_requested");
        }
        assertRowCounts(1, 1, 1);
    }

    @Test
    void differentUniqueViolationDoesNotBecomeEquipmentConflict() throws Exception {
        create(normal).andExpect(status().isCreated());
        when(lookup.findJudgments(List.of(normal))).thenReturn(Map.of(
                normal, new JudgmentTarget(analysis, equipmentB, "Reservoirs", Decision.NORMAL)));
        create(normal).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("internal_error"));
        assertRowCounts(1, 1, 1);
    }

    @Test
    void rejectsMissingUnsubmittedAndMismatchedData() throws Exception {
        create(normal, base + 99).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("judgment_not_found"));
        when(lookup.findJudgments(List.of(anomaly))).thenReturn(Map.of(
                anomaly, new JudgmentTarget(analysis + 1, equipmentA, "TP2", Decision.NORMAL)));
        create(anomaly).andExpect(status().isBadRequest());
        when(lookup.findAnalysis(analysis)).thenReturn(Optional.of(new AnalysisSubmission(false)));
        create(normal).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("analysis_not_submitted"));
        when(lookup.findAnalysis(analysis)).thenReturn(Optional.empty());
        create(normal).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("analysis_not_found"));
        assertRowCounts(0, 0, 0);
    }

    @Test
    void validatesBodyRoleMediaTypeAndCsrf() throws Exception {
        create().andExpect(status().isBadRequest());
        create(normal, normal).andExpect(status().isBadRequest());
        mockMvc.perform(withCsrf(createPost(normal)).with(user(fieldUser)))
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(createPost(normal))).andExpect(status().isUnauthorized());
        mockMvc.perform(createPost(normal).with(user(admin).roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("csrf_invalid"));
        mockMvc.perform(withCsrf(post(PATH).contentType(MediaType.TEXT_PLAIN).content("test"))
                        .with(user(admin).roles("ADMIN")))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(withCsrf(post(PATH).contentType(MediaType.APPLICATION_JSON).content(
                        objectMapper.writeValueAsBytes(Map.of("analysis_id", analysis,
                                "judgment_ids", List.of(normal), "memo", "x".repeat(1001)))))
                        .with(user(admin).roles("ADMIN")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(withCsrf(post(PATH).contentType(MediaType.APPLICATION_JSON).content(
                        objectMapper.writeValueAsBytes(Map.of("analysis_id", analysis,
                                "judgment_ids", List.of(Long.toString(normal))))))
                        .with(user(admin).roles("ADMIN")))
                .andExpect(status().isBadRequest());
        assertRowCounts(0, 0, 0);
    }

    private void assertRowCounts(long requests, long links, long items) {
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM inspection_requests WHERE session_id = ?", Long.class, analysis)).isEqualTo(requests);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM inspection_request_equipments WHERE session_id = ?", Long.class, analysis))
                .isEqualTo(links);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM inspection_items i
                JOIN inspection_requests r ON r.request_id = i.request_id WHERE r.session_id = ?
                """, Long.class, analysis)).isEqualTo(items);
    }

    private ResultActions create(Long... judgmentIds) throws Exception {
        return mockMvc.perform(withCsrf(createPost(judgmentIds)).with(user(admin).roles("ADMIN")));
    }

    private MockHttpServletRequestBuilder createPost(Long... judgmentIds) throws Exception {
        return post(PATH).contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(
                Map.of("analysis_id", analysis, "judgment_ids", List.of(judgmentIds))));
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie cookie = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue());
    }

    private String insertUser(long id, String role) {
        String email = UUID.randomUUID() + "@example.com";
        jdbc.update("""
                INSERT INTO users (user_id, email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, email, UUID.randomUUID().toString(), role, role);
        return email;
    }

    private void insertEquipment(long id) {
        jdbc.update("""
                INSERT INTO equipments (equipment_id, equipment_code, equipment_name, created_at, updated_at)
                VALUES (?, ?, 'Test equipment', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, "INSPECT-" + id);
    }

    private void insertAnalysisFixture(long adminId) {
        jdbc.update("""
                INSERT INTO analysis_sessions (session_id, user_id, data_date, status)
                VALUES (?, ?, DATE_ADD('2000-01-01', INTERVAL ? DAY), 'SUBMITTED')
                """, analysis, adminId, (base - 70_000) / 100);
        insertAnalysisResult(base + 10, base + 11, equipmentA, adminId);
        insertAnalysisResult(base + 12, base + 13, equipmentB, adminId);
        insertJudgment(normal, base + 14, base + 11, adminId, "Reservoirs", "NORMAL");
        insertJudgment(anomaly, base + 15, base + 11, adminId, "TP2", "ACTUAL_ANOMALY");
        insertJudgment(otherEquipment, base + 16, base + 13, adminId, "Outlet", "NORMAL");
    }

    private void insertAnalysisResult(long file, long result, long equipment, long userId) {
        jdbc.update("""
                INSERT INTO uploaded_files
                (file_id, session_id, equipment_id, original_name, file_path, file_size, uploaded_by, validation_status)
                VALUES (?, ?, ?, 'fixture', 'fixture', 1, ?, 'VALID')
                """, file, analysis, equipment, userId);
        jdbc.update("""
                INSERT INTO analysis_results (result_id, session_id, equipment_id, file_id, status)
                VALUES (?, ?, ?, ?, 'COMPLETED')
                """, result, analysis, equipment, file);
    }

    private void insertJudgment(long judgment, long sensor, long result, long user, String sensorName, String decision) {
        jdbc.update("""
                INSERT INTO sensor_results (sensor_result_id, result_id, sensor_name, ai_status)
                VALUES (?, ?, ?, 'NORMAL')
                """, sensor, result, sensorName);
        jdbc.update("""
                INSERT INTO judgments (judgment_id, sensor_result_id, judged_by, judgment, judged_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)
                """, judgment, sensor, user, decision);
    }
}

@SpringBootTest
class InspectionRequestCreateRouteDisabledTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping routes;

    @Test
    @WithMockUser
    void applicationStartsWithoutLookupAndDoesNotRegisterCreateRoute() {
        assertThat(routes.getHandlerMethods().keySet())
                .noneMatch(mapping -> mapping.getPatternValues().contains("/api/inspection-requests"));
    }
}
