package com.plab.backend.judgment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plab.backend.judgment.JudgmentAnalysisGateway.AiStatus;
import com.plab.backend.judgment.JudgmentAnalysisGateway.AnalysisState;
import com.plab.backend.judgment.JudgmentAnalysisGateway.ReviewProgress;
import com.plab.backend.judgment.JudgmentAnalysisGateway.SensorResult;
import com.plab.backend.user.UserService;
import jakarta.servlet.http.Cookie;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:sensor-review;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class SensorReviewControllerTest {

    private static final String PATH = "/api/analyses/{analysis}/equipment/{equipment}/sensors/{sensor}";
    private static final String KEY = "Reservoirs";
    private static final AtomicLong IDS = new AtomicLong(100_000);
    private static final LocalDateTime EARLIER = LocalDateTime.of(2026, 12, 8, 10, 0);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JudgmentRepository judgments;

    @Autowired
    private UserService userService;

    @MockitoBean
    private JudgmentAnalysisGateway gateway;

    private long analysisId;
    private long equipmentId;
    private long sensorId;
    private String fieldUser;
    private String admin;
    private String otherUser;

    @BeforeEach
    void fixture() {
        long base = IDS.addAndGet(100);
        analysisId = base;
        equipmentId = base + 1;
        sensorId = base + 2;
        fieldUser = insertUser("USER");
        otherUser = insertUser("USER");
        admin = insertUser("ADMIN");
        schema();
        jdbc.update("INSERT INTO review_test_sessions VALUES (?, true, false)", analysisId);
        addSensor(sensorId, equipmentId, KEY, AiStatus.NORMAL, false, false);
        when(gateway.findForUpdate(anyLong(), anyLong(), any())).thenAnswer(call ->
                lockAndRead(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
        when(gateway.getReviewProgress(anyLong())).thenAnswer(call -> progress(call.getArgument(0)));
        when(gateway.markReviewedIfNeeded(anyLong(), anyLong(), any())).thenAnswer(call -> {
            long id = call.getArgument(0);
            jdbc.update("""
                    UPDATE review_test_sensors SET reviewed = true, reviewed_by = ?, reviewed_at = ?
                    WHERE id = ? AND reviewed = false
                    """, call.<Long>getArgument(1), call.<LocalDateTime>getArgument(2), id);
            return jdbc.queryForObject("SELECT reviewed_at FROM review_test_sensors WHERE id = ?",
                    LocalDateTime.class, id);
        });
        doAnswer(call -> {
            jdbc.update("UPDATE review_test_sensors SET reviewed = false, reviewed_at = NULL, reviewed_by = NULL WHERE id = ?",
                    call.<Long>getArgument(0));
            return null;
        }).when(gateway).clearReview(anyLong());
    }

    @Test
    void missingJudgmentBlocksReviewButUnanalyzedSensorCanBeReviewedOnlyOnce() throws Exception {
        review(equipmentId, KEY, fieldUser).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("judgments_incomplete"));
        addSensor(sensorId + 1, equipmentId, "TP2", AiStatus.UNANALYZED, false, false);
        long unanalyzed = sensorId + 1;
        review(equipmentId, "TP2", fieldUser).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewed").value(true))
                .andExpect(jsonPath("$.data.sensor").value("TP2"))
                .andExpect(jsonPath("$.data.reviewed_at").value(endsWith("Z")))
                .andExpect(jsonPath("$.data.reviewed_sensor_count").value(1))
                .andExpect(jsonPath("$.data.total_sensor_count").value(2))
                .andExpect(jsonPath("$.data.can_submit").value(false));
        LocalDateTime firstTime = jdbc.queryForObject(
                "SELECT reviewed_at FROM review_test_sensors WHERE id = ?", LocalDateTime.class, unanalyzed);

        review(equipmentId, "TP2", otherUser).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewed_at").value(firstTime.toInstant(ZoneOffset.UTC).toString()))
                .andExpect(jsonPath("$.data.reviewed_sensor_count").value(1));
        assertThat(jdbc.queryForObject("SELECT reviewed_by FROM review_test_sensors WHERE id = ?",
                Long.class, unanalyzed)).isEqualTo(userService.me(fieldUser).user().id());
        assertThat(judgments.findBySensorResultId(unanalyzed)).isEmpty();
    }

    @Test
    void submissionRequiresAllEligibleReviewsAndJudgments() throws Exception {
        completeOtherSixSensors();
        for (int i = 0; i < 7; i++) {
            addSensor(sensorId + 20 + i, equipmentId + 1, "Other" + i,
                    i == 0 ? AiStatus.ANOMALY : AiStatus.UNANALYZED, true, false);
            addSensor(sensorId + 40 + i, equipmentId + 2, "Excluded" + i,
                    AiStatus.NORMAL, false, true);
        }
        insertJudgment(sensorId);
        review(equipmentId, KEY, fieldUser).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.analysis_id").value(analysisId))
                .andExpect(jsonPath("$.data.equipment_id").value(equipmentId))
                .andExpect(jsonPath("$.data.reviewed_sensor_count").value(14))
                .andExpect(jsonPath("$.data.total_sensor_count").value(14))
                .andExpect(jsonPath("$.data.can_submit").value(false));

        insertJudgment(sensorId + 20);
        review(equipmentId, KEY, fieldUser).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewed_sensor_count").value(14))
                .andExpect(jsonPath("$.data.can_submit").value(true));
        review(equipmentId + 2, "Excluded0", fieldUser).andExpect(status().isNotFound());
    }

    @Test
    void rejectsMissingUnopenedSubmittedUnauthorizedAndCsrfRequests() throws Exception {
        review(equipmentId, "Unknown", fieldUser).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("analysis_sensor_not_found"));
        jdbc.update("UPDATE review_test_sessions SET report_open = false WHERE id = ?", analysisId);
        review(equipmentId, KEY, fieldUser).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("analysis_not_completed"));
        jdbc.update("UPDATE review_test_sessions SET report_open = true, submitted = true WHERE id = ?", analysisId);
        review(equipmentId, KEY, fieldUser).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("judgment_submission_locked"));
        review(equipmentId, KEY, admin).andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(put(PATH + "/review", analysisId, equipmentId, KEY)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put(PATH + "/review", analysisId, equipmentId, KEY).with(user(fieldUser)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("csrf_invalid"));
        assertThat(progress(analysisId).reviewedSensorCount()).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void reviewAndJudgmentReadStateOnlyAfterObtainingTheSameSessionLock(boolean reviewFirst) throws Exception {
        completeOtherSixSensors();
        insertJudgment(sensorId);
        var firstHasLock = new CountDownLatch(1);
        var secondAtLock = new CountDownLatch(1);
        var releaseFirst = new CountDownLatch(1);
        var arrivals = new AtomicInteger();
        doAnswer(call -> {
            int order = arrivals.incrementAndGet();
            if (order == 2) {
                secondAtLock.countDown();
            }
            Optional<AnalysisState> state = lockAndRead(analysisId, equipmentId, KEY);
            if (order == 1) {
                firstHasLock.countDown();
                assertThat(releaseFirst.await(10, TimeUnit.SECONDS)).isTrue();
            }
            return state;
        }).when(gateway).findForUpdate(analysisId, equipmentId, KEY);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> (reviewFirst ? review(equipmentId, KEY, fieldUser) : edit()).andReturn());
            try {
                assertThat(firstHasLock.await(10, TimeUnit.SECONDS)).isTrue();
                var second = executor.submit(() -> (reviewFirst ? edit() : review(equipmentId, KEY, fieldUser)).andReturn());
                assertThat(secondAtLock.await(10, TimeUnit.SECONDS)).isTrue();
                releaseFirst.countDown();
                assertThat(first.get(20, TimeUnit.SECONDS).getResponse().getStatus()).isEqualTo(200);
                var secondResponse = second.get(20, TimeUnit.SECONDS).getResponse();
                assertThat(secondResponse.getStatus()).isEqualTo(reviewFirst ? 409 : 200);
                if (reviewFirst) {
                    assertThat(secondResponse.getContentAsString()).contains("judgment_equipment_review_locked");
                }
            } finally {
                releaseFirst.countDown();
            }
        }

        assertThat(progress(analysisId).reviewedSensorCount()).isEqualTo(7);
        assertThat(judgments.findBySensorResultId(sensorId).orElseThrow().getJudgment())
                .isEqualTo(reviewFirst ? Judgment.Decision.NORMAL : Judgment.Decision.ACTUAL_ANOMALY);
    }

    private Optional<AnalysisState> lockAndRead(long analysis, long equipment, String key) {
        assertThat(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel())
                .isEqualTo(Connection.TRANSACTION_READ_COMMITTED);
        var exists = jdbc.query("SELECT id FROM review_test_sessions WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), analysis);
        if (exists.isEmpty()) {
            return Optional.empty();
        }
        var flags = jdbc.queryForMap("SELECT report_open, submitted FROM review_test_sessions WHERE id = ?", analysis);
        var sensor = jdbc.query("""
                SELECT id, sensor_key, ai_status, reviewed FROM review_test_sensors
                WHERE session_id = ? AND equipment_id = ? AND sensor_key = ? AND excluded = false
                """, (rs, row) -> new SensorResult(rs.getLong("id"), rs.getString("sensor_key"),
                AiStatus.valueOf(rs.getString("ai_status")), rs.getBoolean("reviewed")), analysis, equipment, key);
        long reviewed = jdbc.queryForObject("""
                SELECT COUNT(*) FROM review_test_sensors
                WHERE session_id = ? AND equipment_id = ? AND excluded = false AND reviewed = true
                """, Long.class, analysis, equipment);
        return Optional.of(new AnalysisState((Boolean) flags.get("REPORT_OPEN"), (Boolean) flags.get("SUBMITTED"),
                reviewed == 7, sensor.stream().findFirst()));
    }

    private ReviewProgress progress(long analysis) {
        long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM review_test_sensors WHERE session_id = ? AND excluded = false",
                Long.class, analysis);
        long reviewed = jdbc.queryForObject("""
                SELECT COUNT(*) FROM review_test_sensors WHERE session_id = ? AND excluded = false AND reviewed = true
                """, Long.class, analysis);
        var required = jdbc.queryForList("""
                SELECT id FROM review_test_sensors WHERE session_id = ? AND excluded = false AND ai_status <> 'UNANALYZED'
                """, Long.class, analysis);
        return new ReviewProgress(reviewed, total, new HashSet<>(required));
    }

    private void completeOtherSixSensors() {
        for (int i = 1; i <= 6; i++) {
            addSensor(sensorId + i, equipmentId, "Sensor" + i, AiStatus.UNANALYZED, true, false);
        }
    }

    private void addSensor(long id, long equipment, String key, AiStatus status, boolean reviewed, boolean excluded) {
        jdbc.update("""
                INSERT INTO review_test_sensors
                (id, session_id, equipment_id, sensor_key, ai_status, reviewed, reviewed_at, excluded)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, analysisId, equipment, key, status.name(), reviewed, reviewed ? EARLIER : null, excluded);
    }

    private void insertJudgment(long id) {
        judgments.saveAndFlush(Judgment.create(id, userService.me(fieldUser).user().id(),
                Judgment.Decision.NORMAL, EARLIER));
    }

    private String insertUser(String role) {
        String email = UUID.randomUUID() + "@example.com";
        jdbc.update("""
                INSERT INTO users (email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, email, UUID.randomUUID().toString(), role, role);
        return email;
    }

    private void schema() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS review_test_sessions (
                    id BIGINT PRIMARY KEY, report_open BOOLEAN NOT NULL, submitted BOOLEAN NOT NULL
                )
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS review_test_sensors (
                    id BIGINT PRIMARY KEY, session_id BIGINT NOT NULL, equipment_id BIGINT NOT NULL,
                    sensor_key VARCHAR(100) NOT NULL, ai_status VARCHAR(20) NOT NULL, reviewed BOOLEAN NOT NULL,
                    excluded BOOLEAN NOT NULL, reviewed_at TIMESTAMP, reviewed_by BIGINT
                )
                """);
    }

    private ResultActions review(long equipment, String key, String actor) throws Exception {
        return mockMvc.perform(withCsrf(put(PATH + "/review", analysisId, equipment, key)).with(user(actor)));
    }

    private ResultActions edit() throws Exception {
        return mockMvc.perform(withCsrf(put(PATH + "/judgment", analysisId, equipmentId, KEY)
                .contentType(MediaType.APPLICATION_JSON).content("{\"judgment\":\"ACTUAL_ANOMALY\"}")).with(user(fieldUser)));
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie csrf = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue());
    }
}

@SpringBootTest
@AutoConfigureMockMvc
class SensorReviewWithoutAnalysisTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser
    void returnsServiceUnavailableWithoutAnalysisGateway() throws Exception {
        Cookie csrf = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        mockMvc.perform(put("/api/analyses/1/equipment/1/sensors/Reservoirs/review")
                        .cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("judgment_analysis_unavailable"));
    }
}
