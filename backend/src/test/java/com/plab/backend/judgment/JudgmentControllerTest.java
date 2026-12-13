package com.plab.backend.judgment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.judgment.JudgmentAnalysisGateway.AiStatus;
import com.plab.backend.judgment.JudgmentAnalysisGateway.AnalysisState;
import com.plab.backend.judgment.JudgmentAnalysisGateway.SensorResult;
import com.plab.backend.user.UserService;
import jakarta.servlet.http.Cookie;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class JudgmentControllerTest {

    private static final String PATH = "/api/analyses/201/equipment/1/sensors/Reservoirs/judgment";
    private static final AtomicLong SENSOR_IDS = new AtomicLong(10_000);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JudgmentRepository judgments;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserService userService;

    @MockitoBean
    private JudgmentAnalysisGateway analysis;

    private long sensorId;
    private String fieldEmail;
    private String adminEmail;

    @BeforeEach
    void createActors() {
        sensorId = SENSOR_IDS.incrementAndGet();
        fieldEmail = createActor("USER");
        adminEmail = createActor("ADMIN");
    }

    @ParameterizedTest
    @CsvSource({"ANOMALY, ACTUAL_ANOMALY, TRUE_POSITIVE", "ANOMALY, NORMAL, FALSE_POSITIVE",
            "NORMAL, ACTUAL_ANOMALY, FALSE_NEGATIVE", "NORMAL, NORMAL, TRUE_NEGATIVE"})
    void firstJudgmentReturnsComparisonAndResetsReview(AiStatus aiStatus, String decision, String result)
            throws Exception {
        target(aiStatus, true, false, false, true);
        mockMvc.perform(withCsrf(write(decision)).with(user(fieldEmail)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.analysis_id").value(201))
                .andExpect(jsonPath("$.data.equipment_id").value(1))
                .andExpect(jsonPath("$.data.sensor").value("Reservoirs"))
                .andExpect(jsonPath("$.data.ai_status").value(aiStatus.name()))
                .andExpect(jsonPath("$.data.judgment_id").isNumber())
                .andExpect(jsonPath("$.data.judgment").value(decision))
                .andExpect(jsonPath("$.data.result").value(result))
                .andExpect(jsonPath("$.data.reviewed").value(false))
                .andExpect(jsonPath("$.data.judged_by.id").isNumber())
                .andExpect(jsonPath("$.data.judged_by.name").value("USER actor"))
                .andExpect(jsonPath("$.data.judged_by.role").value("USER"))
                .andExpect(jsonPath("$.data.judged_at").value(endsWith("Z")));
        verify(analysis).clearReview(sensorId);
        assertThat(judgments.findBySensorResultId(sensorId).orElseThrow().getJudgment().name()).isEqualTo(decision);
    }

    @Test
    void fieldChangeKeepsIdAndResetsReview() throws Exception {
        var existing = initialJudgment();
        target(AiStatus.ANOMALY, true, false, false, true);
        mockMvc.perform(withCsrf(write("ACTUAL_ANOMALY")).with(user(fieldEmail)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.judgment_id").value(existing.getId()))
                .andExpect(jsonPath("$.data.reviewed").value(false));
        verify(analysis).clearReview(sensorId);
        assertThat(judgments.findBySensorResultId(sensorId).orElseThrow().getJudgment())
                .isEqualTo(Judgment.Decision.ACTUAL_ANOMALY);
    }

    @Test
    void savingSameValuePreservesReview() throws Exception {
        var existing = initialJudgment();
        target(AiStatus.NORMAL, true, false, false, true);
        mockMvc.perform(withCsrf(write("NORMAL")).with(user(fieldEmail)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.judgment_id").value(existing.getId()))
                .andExpect(jsonPath("$.data.reviewed").value(true));
        verify(analysis, never()).clearReview(sensorId);
    }

    @Test
    void adminMayModifySubmittedJudgmentWithoutResettingReview() throws Exception {
        var existing = initialJudgment();
        target(AiStatus.ANOMALY, true, true, true, true);
        mockMvc.perform(withCsrf(write("ACTUAL_ANOMALY")).with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.judgment_id").value(existing.getId()))
                .andExpect(jsonPath("$.data.judged_by.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.reviewed").value(true));
        verify(analysis, never()).clearReview(sensorId);
        assertThat(judgments.findBySensorResultId(sensorId).orElseThrow().getJudgedById())
                .isEqualTo(userService.me(adminEmail).user().id());
    }

    @ParameterizedTest
    @CsvSource({
            "NORMAL, false, false, false, analysis_not_completed",
            "NORMAL, true, true, false, judgment_submission_locked",
            "NORMAL, true, false, true, judgment_equipment_review_locked",
            "UNANALYZED, true, false, false, judgment_sensor_unanalyzed"
    })
    void fieldConflictsDoNotCreateJudgment(AiStatus ai, boolean open, boolean submitted, boolean locked, String code)
            throws Exception {
        target(ai, open, submitted, locked, false);
        mockMvc.perform(withCsrf(write("NORMAL")).with(user(fieldEmail)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value(code));
        assertThat(judgments.findBySensorResultId(sensorId)).isEmpty();
        verify(analysis, never()).clearReview(sensorId);
    }

    @Test
    void adminCannotCreateJudgmentOrEditBeforeSubmission() throws Exception {
        target(AiStatus.NORMAL, true, true, false, true);
        mockMvc.perform(withCsrf(write("NORMAL")).with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isForbidden());
        assertThat(judgments.findBySensorResultId(sensorId)).isEmpty();

        var existing = initialJudgment();
        target(AiStatus.NORMAL, true, false, false, true);
        mockMvc.perform(withCsrf(write("ACTUAL_ANOMALY")).with(user(adminEmail).roles("ADMIN")))
                .andExpect(status().isForbidden());
        assertThat(judgments.findById(existing.getId()).orElseThrow().getJudgment()).isEqualTo(Judgment.Decision.NORMAL);
        verify(analysis, never()).clearReview(sensorId);
    }

    @Test
    void invalidMissingAndUnauthenticatedRequestsAreRejected() throws Exception {
        when(analysis.findForUpdate(201, 1, "Reservoirs"))
                .thenReturn(Optional.of(new AnalysisState(true, false, false, Optional.empty())));
        mockMvc.perform(withCsrf(write("NORMAL")).with(user(fieldEmail)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("analysis_sensor_not_found"));
        mockMvc.perform(withCsrf(write("UNKNOWN")).with(user(fieldEmail)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(withCsrf(put(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"judgment\":\"NORMAL\",\"ai_status\":\"NORMAL\"}")).with(user(fieldEmail)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(withCsrf(write("NORMAL")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));
        mockMvc.perform(write("NORMAL").with(user(fieldEmail)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("csrf_invalid"));
        assertThat(judgments.findBySensorResultId(sensorId)).isEmpty();
    }

    @Test
    void reviewResetFailureRollsBackJudgment() throws Exception {
        target(AiStatus.NORMAL, true, false, false, true);
        doThrow(new BusinessException(JudgmentErrorCode.ANALYSIS_UNAVAILABLE)).when(analysis).clearReview(sensorId);
        mockMvc.perform(withCsrf(write("NORMAL")).with(user(fieldEmail)))
                .andExpect(status().isServiceUnavailable());
        assertThat(judgments.findBySensorResultId(sensorId)).isEmpty();
    }

    @Test
    void absentGatewayFailsBeforeAnyJudgmentIsSaved() {
        var service = new JudgmentService(judgments, userService, Optional.empty());
        assertThatThrownBy(() -> service.save(201, 1, "Reservoirs", Judgment.Decision.NORMAL, fieldEmail))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(JudgmentErrorCode.ANALYSIS_UNAVAILABLE));
        assertThat(judgments.findBySensorResultId(sensorId)).isEmpty();
    }

    private void target(AiStatus ai, boolean open, boolean submitted, boolean locked, boolean reviewed) {
        when(analysis.findForUpdate(201, 1, "Reservoirs")).thenReturn(Optional.of(
                new AnalysisState(open, submitted, locked,
                        Optional.of(new SensorResult(sensorId, "Reservoirs", ai, reviewed)))));
    }

    private Judgment initialJudgment() {
        return judgments.saveAndFlush(Judgment.create(sensorId, userService.me(fieldEmail).user().id(),
                Judgment.Decision.NORMAL, LocalDateTime.of(2026, 12, 8, 10, 0)));
    }

    private String createActor(String role) {
        String email = UUID.randomUUID() + "@example.com";
        jdbc.update("""
                INSERT INTO users (email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, email, UUID.randomUUID().toString(), role + " actor", role);
        return email;
    }

    private MockHttpServletRequestBuilder write(String decision) {
        return put(PATH).contentType(MediaType.APPLICATION_JSON)
                .content("{\"judgment\":\"" + decision + "\"}");
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie cookie = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(cookie).header("X-XSRF-TOKEN", cookie.getValue());
    }
}
