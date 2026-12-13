package com.plab.backend.judgment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.plab.backend.judgment.JudgmentAnalysisGateway.AiStatus;
import com.plab.backend.judgment.JudgmentAnalysisGateway.AnalysisState;
import com.plab.backend.judgment.JudgmentAnalysisGateway.ReviewProgress;
import com.plab.backend.judgment.JudgmentAnalysisGateway.SensorResult;
import com.plab.backend.judgment.JudgmentAnalysisGateway.SubmissionState;
import com.plab.backend.judgment.JudgmentAnalysisGateway.SubmittedAnalysis;
import com.plab.backend.user.UserService;
import jakarta.servlet.http.Cookie;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:judgment-submission;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class JudgmentSubmissionControllerTest {

    private static final String SUBMISSION = "/api/analyses/{analysis_id}/submission";
    private static final String SENSOR = "/api/analyses/{analysis_id}/equipment/{equipment_id}/sensors/{sensor}";
    private static final String KEY = "Reservoirs";
    private static final long EQUIPMENT = 1L;
    private static final AtomicLong IDS = new AtomicLong(120_000);
    private static final LocalDateTime EARLIER = LocalDateTime.of(2026, 12, 8, 10, 0);

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JudgmentRepository judgments;
    @Autowired private UserService users;
    @MockitoBean private JudgmentAnalysisGateway gateway;

    private long analysisId;
    private long sensorId;
    private String fieldUser;
    private String secondUser;
    private String admin;
    private Runnable beforeSessionLock;
    private Runnable afterSessionLock;

    @BeforeEach
    void fixture() {
        analysisId = IDS.addAndGet(100);
        sensorId = analysisId + 1;
        fieldUser = insertUser("USER", "First field user");
        secondUser = insertUser("USER", "Second field user");
        admin = insertUser("ADMIN", "Administrator");
        beforeSessionLock = () -> {};
        afterSessionLock = () -> {};
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS submission_test_sessions (
                    id BIGINT PRIMARY KEY, report_open BOOLEAN NOT NULL, submitter BIGINT, submitted_at TIMESTAMP
                )
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS submission_test_sensors (
                    id BIGINT PRIMARY KEY, session_id BIGINT NOT NULL, equipment_id BIGINT NOT NULL,
                    ai_status VARCHAR(20) NOT NULL, reviewed BOOLEAN NOT NULL, excluded BOOLEAN NOT NULL,
                    reviewed_at TIMESTAMP
                )
                """);
        jdbc.update("INSERT INTO submission_test_sessions VALUES (?, true, NULL, NULL)", analysisId);

        when(gateway.findSubmissionForUpdate(anyLong())).thenAnswer(call -> lockSession(call.getArgument(0)));
        when(gateway.findForUpdate(eq(analysisId), eq(EQUIPMENT), eq(KEY))).thenAnswer(call -> {
            var state = lockSession(analysisId).orElseThrow();
            var sensor = jdbc.queryForObject("SELECT ai_status, reviewed FROM submission_test_sensors WHERE id = ?",
                    (rs, row) -> new SensorResult(sensorId, KEY, AiStatus.valueOf(rs.getString("ai_status")),
                            rs.getBoolean("reviewed")), sensorId);
            return Optional.of(new AnalysisState(state.reportOpen(), state.submitted().isPresent(),
                    reviewedCount() == 7, Optional.of(sensor)));
        });
        when(gateway.getReviewProgress(anyLong())).thenAnswer(call -> progress(call.getArgument(0)));
        when(gateway.markReviewedIfNeeded(anyLong(), anyLong(), any())).thenAnswer(call -> {
            long id = call.getArgument(0);
            jdbc.update("""
                    UPDATE submission_test_sensors SET reviewed = true, reviewed_at = ? WHERE id = ? AND reviewed = false
                    """, call.<LocalDateTime>getArgument(2), id);
            return jdbc.queryForObject("SELECT reviewed_at FROM submission_test_sensors WHERE id = ?",
                    LocalDateTime.class, id);
        });
        doAnswer(call -> {
            jdbc.update("UPDATE submission_test_sensors SET reviewed = false, reviewed_at = NULL WHERE id = ?",
                    call.<Long>getArgument(0));
            return null;
        }).when(gateway).clearReview(anyLong());
        when(gateway.submit(anyLong(), anyLong(), any())).thenAnswer(call -> {
            long id = call.getArgument(0);
            long actor = call.getArgument(1);
            LocalDateTime at = call.getArgument(2);
            assertThat(jdbc.update("""
                    UPDATE submission_test_sessions SET submitter = ?, submitted_at = ?
                    WHERE id = ? AND submitter IS NULL
                    """, actor, at, id)).isEqualTo(1);
            return new SubmittedAnalysis(actor, at);
        });
    }

    @Test
    void excludedEquipmentDoesNotBlockSubmissionAndRetriesKeepFirstSubmitter() throws Exception {
        addEquipment(AiStatus.NORMAL, true, true);
        insertJudgment();
        addSensor(sensorId + 20, EQUIPMENT + 1, AiStatus.NORMAL, false, true);

        var first = submit(fieldUser).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.analysis_id").value(analysisId))
                .andExpect(jsonPath("$.data.submission_status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.submitted_by.id").value(users.me(fieldUser).user().id()))
                .andExpect(jsonPath("$.data.submitted_by.name").value("First field user"))
                .andExpect(jsonPath("$.data.submitted_at").value(endsWith("Z"))).andReturn();
        // A retry uses the persisted submission, even if a later progress read would fail.
        jdbc.update("UPDATE submission_test_sensors SET reviewed = false WHERE id = ?", sensorId);
        var retry = submit(secondUser).andExpect(status().isOk()).andReturn();
        assertThat(mapper.readTree(retry.getResponse().getContentAsByteArray()))
                .isEqualTo(mapper.readTree(first.getResponse().getContentAsByteArray()));
        verify(gateway, times(1)).submit(eq(analysisId), anyLong(), any());
        verify(gateway, times(1)).getReviewProgress(analysisId);
    }

    @Test
    void checksReportsJudgmentsAndReviewsBeforeSaving() throws Exception {
        submit(fieldUser).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("analysis_not_completed"));
        addEquipment(AiStatus.NORMAL, false, true);
        submit(fieldUser).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("judgments_incomplete"));
        insertJudgment();
        submit(fieldUser).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("equipment_review_incomplete"));
        jdbc.update("UPDATE submission_test_sessions SET report_open = false WHERE id = ?", analysisId);
        submit(fieldUser).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("analysis_not_completed"));
        mockMvc.perform(withCsrf(post(SUBMISSION, Long.MAX_VALUE)).with(user(fieldUser)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("analysis_not_found"));
        assertThat(isSubmitted()).isFalse();
    }

    @Test
    void rejectsUnauthenticatedAdminAndMissingCsrf() throws Exception {
        mockMvc.perform(withCsrf(post(SUBMISSION, analysisId))).andExpect(status().isUnauthorized());
        mockMvc.perform(withCsrf(post(SUBMISSION, analysisId)).with(user(admin).roles("ADMIN")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("forbidden"));
        mockMvc.perform(post(SUBMISSION, analysisId).with(user(fieldUser)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("csrf_invalid"));
        assertThat(isSubmitted()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void ordersFinalReviewAndSubmissionUnderTheSameSessionLock(boolean submissionFirst) throws Exception {
        addEquipment(AiStatus.UNANALYZED, false, true);
        Callable<MvcResult> submission = () -> submit(fieldUser).andReturn();
        Callable<MvcResult> review = () -> mockMvc.perform(withCsrf(put(SENSOR + "/review", analysisId, EQUIPMENT, KEY))
                .with(user(fieldUser))).andReturn();

        var results = race(submissionFirst ? submission : review, submissionFirst ? review : submission);
        var submissionResult = results[submissionFirst ? 0 : 1];
        var reviewResult = results[submissionFirst ? 1 : 0];
        assertThat(reviewResult.getResponse().getStatus()).isEqualTo(200);
        assertThat(reviewResult.getResponse().getContentAsString()).contains("\"can_submit\":true");
        assertThat(submissionResult.getResponse().getStatus()).isEqualTo(submissionFirst ? 409 : 200);
        if (submissionFirst) {
            assertThat(submissionResult.getResponse().getContentAsString()).contains("equipment_review_incomplete");
        }
        assertThat(isSubmitted()).isEqualTo(!submissionFirst);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void ordersJudgmentEditAndSubmissionUnderTheSameSessionLock(boolean submissionFirst) throws Exception {
        addEquipment(AiStatus.NORMAL, true, submissionFirst);
        insertJudgment();
        Callable<MvcResult> submission = () -> submit(fieldUser).andReturn();
        Callable<MvcResult> edit = () -> mockMvc.perform(withCsrf(put(SENSOR + "/judgment", analysisId, EQUIPMENT, KEY)
                .contentType(MediaType.APPLICATION_JSON).content("{\"judgment\":\"ACTUAL_ANOMALY\"}"))
                .with(user(fieldUser))).andReturn();

        var results = race(submissionFirst ? submission : edit, submissionFirst ? edit : submission);
        assertThat(results[0].getResponse().getStatus()).isEqualTo(200);
        assertThat(results[1].getResponse().getStatus()).isEqualTo(409);
        assertThat(results[1].getResponse().getContentAsString()).contains(
                submissionFirst ? "judgment_submission_locked" : "equipment_review_incomplete");
        assertThat(isSubmitted()).isEqualTo(submissionFirst);
        assertThat(judgments.findBySensorResultId(sensorId).orElseThrow().getJudgment())
                .isEqualTo(submissionFirst ? Judgment.Decision.NORMAL : Judgment.Decision.ACTUAL_ANOMALY);
        assertThat(reviewedCount()).isEqualTo(submissionFirst ? 7 : 5);
    }

    private MvcResult[] race(Callable<MvcResult> first, Callable<MvcResult> second) throws Exception {
        var firstAcquired = new CountDownLatch(1);
        var secondWaiting = new CountDownLatch(1);
        var releaseFirst = new CountDownLatch(1);
        var arriving = new AtomicInteger();
        var holding = new AtomicInteger();
        beforeSessionLock = () -> {
            if (arriving.incrementAndGet() == 2) {
                secondWaiting.countDown();
            }
        };
        afterSessionLock = () -> {
            if (holding.incrementAndGet() == 1) {
                firstAcquired.countDown();
                await(releaseFirst);
            }
        };

        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(first);
            try {
                await(firstAcquired);
                var b = executor.submit(second);
                await(secondWaiting);
                releaseFirst.countDown();
                return new MvcResult[]{a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS)};
            } finally {
                releaseFirst.countDown();
            }
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }

    private Optional<SubmissionState> lockSession(long id) {
        assertThat(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel())
                .isEqualTo(Connection.TRANSACTION_READ_COMMITTED);
        beforeSessionLock.run();
        var state = jdbc.query("""
                SELECT report_open, submitter, submitted_at FROM submission_test_sessions WHERE id = ? FOR UPDATE
                """, (rs, row) -> {
            Long actor = rs.getObject("submitter", Long.class);
            return new SubmissionState(rs.getBoolean("report_open"), actor == null ? Optional.empty()
                    : Optional.of(new SubmittedAnalysis(actor, rs.getObject("submitted_at", LocalDateTime.class))));
        }, id).stream().findFirst();
        afterSessionLock.run();
        return state;
    }

    private ReviewProgress progress(long id) {
        long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM submission_test_sensors WHERE session_id = ? AND excluded = false", Long.class, id);
        var required = jdbc.queryForList("""
                SELECT id FROM submission_test_sensors WHERE session_id = ? AND excluded = false AND ai_status <> 'UNANALYZED'
                """, Long.class, id);
        return new ReviewProgress(reviewedCount(), total, new HashSet<>(required));
    }

    private long reviewedCount() {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM submission_test_sensors WHERE session_id = ? AND excluded = false AND reviewed = true
                """, Long.class, analysisId);
    }

    private boolean isSubmitted() {
        return jdbc.queryForObject("SELECT submitted_at IS NOT NULL FROM submission_test_sessions WHERE id = ?",
                Boolean.class, analysisId);
    }

    private void addEquipment(AiStatus targetStatus, boolean targetReviewed, boolean otherSixReviewed) {
        addSensor(sensorId, EQUIPMENT, targetStatus, targetReviewed, false);
        for (int index = 1; index <= 6; index++) {
            addSensor(sensorId + index, EQUIPMENT, AiStatus.UNANALYZED, otherSixReviewed || index < 6, false);
        }
    }

    private void addSensor(long id, long equipment, AiStatus status, boolean reviewed, boolean excluded) {
        jdbc.update("INSERT INTO submission_test_sensors VALUES (?, ?, ?, ?, ?, ?, ?)",
                id, analysisId, equipment, status.name(), reviewed, excluded, reviewed ? EARLIER : null);
    }

    private void insertJudgment() {
        judgments.saveAndFlush(Judgment.create(sensorId, users.me(fieldUser).user().id(),
                Judgment.Decision.NORMAL, EARLIER));
    }

    private String insertUser(String role, String name) {
        String email = UUID.randomUUID() + "@example.com";
        jdbc.update("""
                INSERT INTO users (email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, email, UUID.randomUUID().toString(), name, role);
        return email;
    }

    private ResultActions submit(String actor) throws Exception {
        return mockMvc.perform(withCsrf(post(SUBMISSION, analysisId)).with(user(actor)));
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie csrf = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue());
    }
}

@SpringBootTest
@AutoConfigureMockMvc
class JudgmentSubmissionWithoutAnalysisTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser
    void notifiesCallerWhenAnalysisServiceIsAbsent() throws Exception {
        Cookie csrf = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        mockMvc.perform(post("/api/analyses/201/submission").cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("judgment_analysis_unavailable"));
    }
}
