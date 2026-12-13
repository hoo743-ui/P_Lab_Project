package com.plab.backend.judgment;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plab.backend.judgment.JudgmentAnalysisGateway.AiStatus;
import com.plab.backend.judgment.JudgmentAnalysisGateway.AnalysisState;
import com.plab.backend.judgment.JudgmentAnalysisGateway.ExplanationStatus;
import com.plab.backend.judgment.JudgmentAnalysisGateway.JudgmentReport;
import com.plab.backend.judgment.JudgmentAnalysisGateway.ReportSensor;
import com.plab.backend.judgment.JudgmentAnalysisGateway.SensorResult;
import com.plab.backend.judgment.JudgmentInspectionLookup.InspectionState;
import com.plab.backend.user.UserService;
import jakarta.servlet.http.Cookie;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:judgment-read;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class JudgmentReadControllerTest {

    private static final String PATH = "/api/analyses/{analysis_id}/judgments";
    private static final long ANALYSIS = 201;
    private static final AtomicLong IDS = new AtomicLong(110_000);
    private static final LocalDateTime JUDGED_AT = LocalDateTime.of(2026, 12, 8, 10, 0);

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JudgmentRepository judgments;
    @Autowired private UserService userService;
    @MockitoBean private JudgmentAnalysisGateway analysis;
    @MockitoBean private JudgmentInspectionLookup inspections;

    private long sensorId;
    private String fieldUser;
    private String admin;

    @BeforeEach
    void fixture() {
        sensorId = IDS.addAndGet(20);
        fieldUser = insertUser("USER", "Field operator");
        admin = insertUser("ADMIN", "Administrator");
    }

    @Test
    void sortsAndAggregatesEligibleSensorsAndReadsSavedExplanations() throws Exception {
        var judgment = save(sensorId, Judgment.Decision.ACTUAL_ANOMALY);
        save(sensorId + 2, Judgment.Decision.NORMAL);
        when(analysis.findJudgmentReport(ANALYSIS)).thenReturn(Optional.of(new JudgmentReport(true, false, List.of(
                sensor(sensorId + 1, 2, "TP2", AiStatus.NORMAL, false, false, ExplanationStatus.PENDING),
                sensor(sensorId, 1, "Reservoirs", AiStatus.ANOMALY, true, false, ExplanationStatus.SUCCESS),
                sensor(sensorId + 3, 3, "TP2", AiStatus.NORMAL, true, true, ExplanationStatus.SUCCESS),
                sensor(sensorId + 2, 1, "TP3", AiStatus.UNANALYZED, true, false, ExplanationStatus.FAILED)))));
        when(inspections.findInspectionState(ANALYSIS, Set.of(judgment.getId()), Set.of(1L, 2L)))
                .thenReturn(new InspectionState(Set.of(), Set.of()));

        mockMvc.perform(get(PATH, ANALYSIS).with(user(fieldUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.analysis_id").value(ANALYSIS))
                .andExpect(jsonPath("$.data.submission_status").value("DRAFT"))
                .andExpect(jsonPath("$.data.total_sensor_count").value(3))
                .andExpect(jsonPath("$.data.reviewed_sensor_count").value(2))
                .andExpect(jsonPath("$.data.pending_judgment_count").value(1))
                .andExpect(jsonPath("$.data.can_submit").value(false))
                .andExpect(jsonPath("$.data.items", hasSize(3)))
                .andExpect(jsonPath("$.data.items[0].sensor").value("TP3"))
                .andExpect(jsonPath("$.data.items[0].display_order").value(2))
                .andExpect(jsonPath("$.data.items[0].ai_status").value("UNANALYZED"))
                .andExpect(jsonPath("$.data.items[0].unanalyzed_reason").value("INSUFFICIENT_DATA"))
                .andExpect(jsonPath("$.data.items[0].judgment_id").value((Object) null))
                .andExpect(jsonPath("$.data.items[0].judgment").value((Object) null))
                .andExpect(jsonPath("$.data.items[0].result").value((Object) null))
                .andExpect(jsonPath("$.data.items[0].judged_by").value((Object) null))
                .andExpect(jsonPath("$.data.items[0].judged_at").value((Object) null))
                .andExpect(jsonPath("$.data.items[0].reviewed").value(true))
                .andExpect(jsonPath("$.data.items[0].ai_explanation").value((Object) null))
                .andExpect(jsonPath("$.data.items[0].explanation_status").value("FAILED"))
                .andExpect(jsonPath("$.data.items[1].sensor").value("Reservoirs"))
                .andExpect(jsonPath("$.data.items[1].sensor_type").value("ANALOG"))
                .andExpect(jsonPath("$.data.items[1].display_order").value(5))
                .andExpect(jsonPath("$.data.items[1].result").value("TRUE_POSITIVE"))
                .andExpect(jsonPath("$.data.items[1].judged_by.name").value("Field operator"))
                .andExpect(jsonPath("$.data.items[1].judged_by.role").value("USER"))
                .andExpect(jsonPath("$.data.items[1].judged_at").value("2026-12-08T10:00:00Z"))
                .andExpect(jsonPath("$.data.items[1].ai_explanation").value("Saved sensor explanation"))
                .andExpect(jsonPath("$.data.items[1].explanation_status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.items[2].equipment_id").value(2))
                .andExpect(jsonPath("$.data.items[2].equipment_code").value("P-02"))
                .andExpect(jsonPath("$.data.items[2].judgment_id").value((Object) null))
                .andExpect(jsonPath("$.data.items[2].result").value((Object) null))
                .andExpect(jsonPath("$.data.items[2].ai_explanation").value((Object) null))
                .andExpect(jsonPath("$.data.items[2].explanation_status").value("PENDING"));
    }

    @Test
    void calculatesInspectionFlagsIndependentlyAndReflectsAdminUpdate() throws Exception {
        var selected = save(sensorId, Judgment.Decision.NORMAL);
        var skipped = save(sensorId + 1, Judgment.Decision.NORMAL);
        var freshNormal = save(sensorId + 2, Judgment.Decision.NORMAL);
        var freshAnomaly = save(sensorId + 3, Judgment.Decision.ACTUAL_ANOMALY);
        var selectedSensor = sensor(sensorId, 1, "TP2", AiStatus.NORMAL, true, false, ExplanationStatus.SUCCESS);
        when(analysis.findJudgmentReport(ANALYSIS)).thenReturn(Optional.of(new JudgmentReport(true, true, List.of(
                selectedSensor,
                sensor(sensorId + 1, 1, "TP3", AiStatus.NORMAL, true, false, ExplanationStatus.SUCCESS),
                sensor(sensorId + 2, 2, "TP2", AiStatus.NORMAL, true, false, ExplanationStatus.SUCCESS),
                sensor(sensorId + 3, 2, "TP3", AiStatus.ANOMALY, true, false, ExplanationStatus.SUCCESS)))));
        var ids = Set.of(selected.getId(), skipped.getId(), freshNormal.getId(), freshAnomaly.getId());
        when(inspections.findInspectionState(ANALYSIS, ids, Set.of(1L, 2L)))
                .thenReturn(new InspectionState(Set.of(selected.getId()), Set.of(1L)));
        when(analysis.findForUpdate(ANALYSIS, 1, "TP2")).thenReturn(Optional.of(new AnalysisState(
                true, true, true, Optional.of(new SensorResult(sensorId, "TP2", AiStatus.NORMAL, true)))));

        Cookie csrf = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        mockMvc.perform(put("/api/analyses/201/equipment/1/sensors/TP2/judgment").with(user(admin).roles("ADMIN"))
                        .cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"judgment\":\"ACTUAL_ANOMALY\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get(PATH, ANALYSIS).with(user(admin).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submission_status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.can_submit").value(false))
                .andExpect(jsonPath("$.data.items[0].judgment_id").value(selected.getId()))
                .andExpect(jsonPath("$.data.items[0].result").value("FALSE_NEGATIVE"))
                .andExpect(jsonPath("$.data.items[0].judged_by.name").value("Administrator"))
                .andExpect(jsonPath("$.data.items[0].judged_by.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.items[0].inspection_requested").value(true))
                .andExpect(jsonPath("$.data.items[0].can_request_inspection").value(false))
                .andExpect(jsonPath("$.data.items[1].inspection_requested").value(false))
                .andExpect(jsonPath("$.data.items[1].can_request_inspection").value(false))
                .andExpect(jsonPath("$.data.items[2].inspection_requested").value(false))
                .andExpect(jsonPath("$.data.items[2].can_request_inspection").value(true))
                .andExpect(jsonPath("$.data.items[3].can_request_inspection").value(true));
        mockMvc.perform(get(PATH, ANALYSIS).with(user(fieldUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.can_submit").value(false))
                .andExpect(jsonPath("$.data.items[0].inspection_requested").value(true))
                .andExpect(jsonPath("$.data.items[2].can_request_inspection").value(false))
                .andExpect(jsonPath("$.data.items[3].can_request_inspection").value(false));
    }

    @Test
    void onlyFieldUsersMaySubmitAnEntirelyReviewedDraft() throws Exception {
        var judgment = save(sensorId, Judgment.Decision.NORMAL);
        when(analysis.findJudgmentReport(ANALYSIS)).thenReturn(Optional.of(new JudgmentReport(true, false, List.of(
                sensor(sensorId, 1, "TP2", AiStatus.NORMAL, true, false, ExplanationStatus.SUCCESS)))));
        when(inspections.findInspectionState(ANALYSIS, Set.of(judgment.getId()), Set.of(1L)))
                .thenReturn(new InspectionState(Set.of(), Set.of()));

        mockMvc.perform(get(PATH, ANALYSIS).with(user(fieldUser))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pending_judgment_count").value(0))
                .andExpect(jsonPath("$.data.can_submit").value(true));
        mockMvc.perform(get(PATH, ANALYSIS).with(user(admin).roles("ADMIN"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.can_submit").value(false))
                .andExpect(jsonPath("$.data.items[0].can_request_inspection").value(false));
    }

    @Test
    void inaccessibleOrUnopenedAnalysisAndUnauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get(PATH, ANALYSIS)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));
        when(analysis.findJudgmentReport(ANALYSIS)).thenReturn(Optional.empty());
        mockMvc.perform(get(PATH, ANALYSIS).with(user(fieldUser))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("analysis_not_found"));
        when(analysis.findJudgmentReport(ANALYSIS))
                .thenReturn(Optional.of(new JudgmentReport(false, false, List.of())));
        mockMvc.perform(get(PATH, ANALYSIS).with(user(fieldUser))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("analysis_not_completed"));
        verifyNoInteractions(inspections);
    }

    private ReportSensor sensor(long id, long equipment, String key, AiStatus status, boolean reviewed,
                                boolean excluded, ExplanationStatus explanationStatus) {
        return new ReportSensor(id, equipment, "P-0" + equipment, key, status,
                status == AiStatus.UNANALYZED ? "INSUFFICIENT_DATA" : null, reviewed, excluded,
                "Saved sensor explanation", explanationStatus);
    }

    private Judgment save(long id, Judgment.Decision decision) {
        return judgments.saveAndFlush(Judgment.create(id, userService.me(fieldUser).user().id(), decision, JUDGED_AT));
    }

    private String insertUser(String role, String name) {
        String email = UUID.randomUUID() + "@example.com";
        jdbc.update("""
                INSERT INTO users (email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, email, UUID.randomUUID().toString(), name, role);
        return email;
    }
}

@SpringBootTest
@AutoConfigureMockMvc
class JudgmentReadWithoutLookupTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JudgmentAnalysisGateway analysis;

    @Test
    @WithMockUser
    void missingInspectionServiceReturns503BeforeReadingAnalysis() throws Exception {
        mockMvc.perform(get("/api/analyses/201/judgments"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("judgment_analysis_unavailable"));
        verify(analysis, org.mockito.Mockito.never()).findJudgmentReport(201);
    }
}
