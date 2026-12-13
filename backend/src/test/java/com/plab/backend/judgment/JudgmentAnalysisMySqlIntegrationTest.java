package com.plab.backend.judgment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.judgment.dto.SensorReviewResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "plab.judgment.analysis-integration-enabled=true")
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "MIGRATION_TEST_DB_URL", matches = ".+")
class JudgmentAnalysisMySqlIntegrationTest {

    private static final AtomicLong IDS = new AtomicLong(80_000);

    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private JudgmentService judgments;
    @Autowired private JudgmentAnalysisGateway gateway;
    @Autowired private SensorReviewService reviews;
    @Autowired private JudgmentSubmissionService submissions;
    @Autowired private PlatformTransactionManager transactions;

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
    void savesJudgmentReviewsLastSensorAndPreservesFirstSubmission() {
        var fixture = fixture();
        var saved = judgments.save(fixture.id(), fixture.id(), "TP2", Judgment.Decision.NORMAL, fixture.email());
        assertThat(saved.judgmentId()).isPositive();
        assertThat(checked(fixture.id())).isFalse();

        var reviewed = reviewLast(fixture);
        assertThat(reviewed.canSubmit()).isTrue();
        assertThat(reviewed.reviewedSensorCount()).isEqualTo(7);
        assertThat(reviewed.totalSensorCount()).isEqualTo(7);
        assertThat(checked(fixture.id())).isTrue();
        assertThat(jdbc.queryForObject("select reviewed_at from sensor_results where sensor_result_id=?",
                LocalDateTime.class, fixture.id())).isEqualTo(LocalDateTime.ofInstant(reviewed.reviewedAt(), ZoneOffset.UTC));

        var first = submissions.submit(fixture.id(), fixture.email());
        var second = submissions.submit(fixture.id(), fixture.otherEmail());
        assertThat(first.submittedBy().id()).isEqualTo(fixture.id());
        assertThat(second).isEqualTo(first);
        assertThat(jdbc.queryForObject("select submitted_by from analysis_sessions where session_id=?",
                Long.class, fixture.id())).isEqualTo(fixture.id());
        assertThat(jdbc.queryForObject("select submitted_at from analysis_sessions where session_id=?",
                LocalDateTime.class, fixture.id())).isEqualTo(LocalDateTime.ofInstant(first.submittedAt(), ZoneOffset.UTC));
        assertThat(sessionStatus(fixture.id())).isEqualTo("SUBMITTED");
    }

    @Test
    void excludedEquipmentCannotBeJudgedOrReviewedAndDoesNotCount() throws Exception {
        var fixture = fixture();
        long excluded = fixture.id() + 20;
        String path = "/api/analyses/%d/equipment/%d/sensors/TP2".formatted(fixture.id(), excluded);
        mvc.perform(put(path + "/judgment").with(user(fixture.email())).with(csrf())
                        .contentType("application/json").content("{\"judgment\":\"NORMAL\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("analysis_sensor_not_found"));
        mvc.perform(put(path + "/review").with(user(fixture.email())).with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("analysis_sensor_not_found"));
        assertThat(checked(excluded)).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from judgments where sensor_result_id=?",
                Long.class, excluded)).isZero();

        judgments.save(fixture.id(), fixture.id(), "TP2", Judgment.Decision.NORMAL, fixture.email());
        var reviewed = reviewLast(fixture);
        assertThat(reviewed.totalSensorCount()).isEqualTo(7);
        assertThat(reviewed.canSubmit()).isTrue();
    }

    @Test
    void handlesAnomalyAndLegacyUppercaseStatuses() {
        var fixture = fixture();
        jdbc.update("update sensor_results set ai_status='anomaly' where sensor_result_id=?", fixture.id());
        var saved = judgments.save(fixture.id(), fixture.id(), "TP2", Judgment.Decision.NORMAL, fixture.email());
        assertThat(saved.aiStatus()).isEqualTo(JudgmentAnalysisGateway.AiStatus.ANOMALY);

        jdbc.update("update sensor_results set ai_status='ANOMALY' where sensor_result_id=?", fixture.id());
        var edited = judgments.save(fixture.id(), fixture.id(), "TP2",
                Judgment.Decision.ACTUAL_ANOMALY, fixture.email());
        assertThat(edited.judgmentId()).isEqualTo(saved.judgmentId());
        assertThat(edited.aiStatus()).isEqualTo(JudgmentAnalysisGateway.AiStatus.ANOMALY);
        assertThat(reviewLast(fixture).canSubmit()).isTrue();
    }

    @Test
    void rejectsUnsupportedStoredStatusWithoutSavingJudgment() {
        var fixture = fixture();
        jdbc.update("update sensor_results set ai_status='unexpected' where sensor_result_id=?", fixture.id());

        assertThatThrownBy(() -> judgments.save(fixture.id(), fixture.id(), "TP2",
                Judgment.Decision.NORMAL, fixture.email()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Unsupported stored AI sensor status");
        assertThat(jdbc.queryForObject("select count(*) from judgments where sensor_result_id=?",
                Long.class, fixture.id())).isZero();
    }

    @Test
    void mapsStoredReportInHttpResponse() throws Exception {
        var fixture = fixture();
        jdbc.update("update sensor_results set ai_explanation='Stored explanation', explanation_status='SUCCESS' "
                + "where sensor_result_id=?", fixture.id());
        jdbc.update("update sensor_results set ai_failure_reason='insufficient_data', explanation_status='FAILED' "
                + "where sensor_result_id=?", fixture.id() + 1);

        var transaction = new TransactionTemplate(transactions);
        transaction.setReadOnly(true);
        var report = transaction.execute(status -> gateway.findJudgmentReport(fixture.id()).orElseThrow());
        assertThat(report.reportOpen()).isTrue();
        assertThat(report.submitted()).isFalse();
        assertThat(report.sensors()).hasSize(7).allSatisfy(sensor -> {
            assertThat(sensor.equipmentId()).isEqualTo(fixture.id());
            assertThat(sensor.equipmentCode()).isEqualTo("TEST-" + fixture.id());
            assertThat(sensor.excluded()).isFalse();
        });
        assertThat(report.sensors()).contains(
                new JudgmentAnalysisGateway.ReportSensor(fixture.id(), fixture.id(), "TEST-" + fixture.id(),
                        "TP2", JudgmentAnalysisGateway.AiStatus.NORMAL, null, false, false,
                        "Stored explanation", JudgmentAnalysisGateway.ExplanationStatus.SUCCESS),
                new JudgmentAnalysisGateway.ReportSensor(fixture.id() + 1, fixture.id(), "TEST-" + fixture.id(),
                        "TP3", JudgmentAnalysisGateway.AiStatus.UNANALYZED, "insufficient_data", true, false,
                        null, JudgmentAnalysisGateway.ExplanationStatus.FAILED));
        assertThat(report.sensors()).anyMatch(sensor ->
                sensor.explanationStatus() == JudgmentAnalysisGateway.ExplanationStatus.PENDING);

        assertThatThrownBy(() -> transaction.execute(status -> gateway.findJudgmentReport(Long.MAX_VALUE)))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.NOT_FOUND));
        judgments.save(fixture.id(), fixture.id(), "TP2", Judgment.Decision.NORMAL, fixture.email());
        reviewLast(fixture);
        submissions.submit(fixture.id(), fixture.email());
        var submitted = transaction.execute(status -> gateway.findJudgmentReport(fixture.id()).orElseThrow());
        assertThat(submitted.submitted()).isTrue();
        assertThat(submitted.sensors()).anyMatch(sensor -> sensor.sensor().equals("TP2") && sensor.reviewed());

        mvc.perform(get("/api/analyses/{analysis_id}/judgments", fixture.id()).with(user(fixture.email())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.submission_status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.total_sensor_count").value(7))
                .andExpect(jsonPath("$.data.items[0].ai_explanation").value("Stored explanation"))
                .andExpect(jsonPath("$.data.items[0].explanation_status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.items[1].unanalyzed_reason").value("insufficient_data"))
                .andExpect(jsonPath("$.data.items[1].explanation_status").value("FAILED"));
        mvc.perform(get("/api/analyses/{analysis_id}/judgments", Long.MAX_VALUE).with(user(fixture.email())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("not_found"))
                .andExpect(jsonPath("$.error.fields").doesNotExist());
    }

    @Test
    void reportsActualInspectionFlagsForAdminAndFieldUser() throws Exception {
        var fixture = fixture();
        long id = fixture.id();
        long otherEquipment = id + 30;
        jdbc.update("update users set role='ADMIN' where user_id=?", id + 1);
        insertResult(id, otherEquipment, "COMPLETED");
        insertSensor(otherEquipment, otherEquipment, "TP2", "anomaly", false);
        jdbc.update("update sensor_results set ai_status='normal' where sensor_result_id=?", id + 1);

        var assigned = judgments.save(id, id, "TP2", Judgment.Decision.NORMAL, fixture.email());
        judgments.save(id, id, "TP3", Judgment.Decision.NORMAL, fixture.email());
        judgments.save(id, otherEquipment, "TP2", Judgment.Decision.ACTUAL_ANOMALY, fixture.email());
        reviewLast(fixture);
        reviews.review(id, id, "TP3", fixture.email());
        reviews.review(id, otherEquipment, "TP2", fixture.email());
        submissions.submit(id, fixture.email());
        jdbc.update("""
                insert into inspection_requests(request_id,session_id,admin_id,status,requested_at,closes_at)
                values(?,?,?,'COMPLETED',UTC_TIMESTAMP(),UTC_TIMESTAMP()+INTERVAL 1 HOUR)
                """, id, id, id + 1);
        jdbc.update("""
                insert into inspection_request_equipments(request_equipment_id,request_id,session_id,equipment_id)
                values(?,?,?,?)
                """, id, id, id, id);
        jdbc.update("""
                insert into inspection_items(item_id,request_id,request_equipment_id,judgment_id)
                values(?,?,?,?)
                """, id, id, id, assigned.judgmentId());

        String route = "/api/analyses/{analysis_id}/judgments";
        mvc.perform(get(route, id).with(user(fixture.otherEmail()).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].sensor").value("TP2"))
                .andExpect(jsonPath("$.data.items[0].inspection_requested").value(true))
                .andExpect(jsonPath("$.data.items[0].can_request_inspection").value(false))
                .andExpect(jsonPath("$.data.items[1].sensor").value("TP3"))
                .andExpect(jsonPath("$.data.items[1].inspection_requested").value(false))
                .andExpect(jsonPath("$.data.items[1].can_request_inspection").value(false))
                .andExpect(jsonPath("$.data.items[7].equipment_id").value(otherEquipment))
                .andExpect(jsonPath("$.data.items[7].inspection_requested").value(false))
                .andExpect(jsonPath("$.data.items[7].can_request_inspection").value(true));
        mvc.perform(get(route, id).with(user(fixture.email()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[7].inspection_requested").value(false))
                .andExpect(jsonPath("$.data.items[7].can_request_inspection").value(false));
    }

    @ParameterizedTest
    @EnumSource(Sequence.class)
    void concurrentRequestsWaitForSameSessionAndSeeCommittedState(Sequence order) throws Exception {
        var fixture = fixture();
        var saved = judgments.save(fixture.id(), fixture.id(), "TP2", Judgment.Decision.NORMAL, fixture.email());
        if (order == Sequence.EDIT_THEN_REVIEW) {
            reviews.review(fixture.id(), fixture.id(), "TP2", fixture.email());
            jdbc.update("update sensor_results set reviewed=false, reviewed_by=null, reviewed_at=null where sensor_result_id=?",
                    fixture.id() + 1);
        }
        if (order == Sequence.SUBMIT_THEN_EDIT || order == Sequence.SUBMIT_THEN_REVIEW) {
            reviewLast(fixture);
        }

        Callable<?> first = switch (order) {
            case EDIT_THEN_REVIEW -> () -> edit(fixture);
            case REVIEW_THEN_EDIT, REVIEW_THEN_SUBMIT -> () -> reviewLast(fixture);
            case SUBMIT_THEN_EDIT, SUBMIT_THEN_REVIEW -> () -> submissions.submit(fixture.id(), fixture.email());
        };
        Callable<?> second = switch (order) {
            case EDIT_THEN_REVIEW -> () -> reviews.review(fixture.id(), fixture.id(), "TP3", fixture.email());
            case REVIEW_THEN_EDIT, SUBMIT_THEN_EDIT -> () -> edit(fixture);
            case REVIEW_THEN_SUBMIT -> () -> submissions.submit(fixture.id(), fixture.otherEmail());
            case SUBMIT_THEN_REVIEW -> () -> reviewLast(fixture);
        };

        var transaction = new TransactionTemplate(transactions);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var waiting = transaction.execute(status -> {
                assertThat(jdbc.queryForObject("select @@transaction_isolation", String.class))
                        .isEqualTo("READ-COMMITTED");
                call(first);
                var result = executor.submit(second);
                awaitSessionLock(fixture.id());
                assertThat(result.isDone()).isFalse();
                return result;
            });

            switch (order) {
                case EDIT_THEN_REVIEW -> {
                    var reviewed = (SensorReviewResponse) waiting.get(10, TimeUnit.SECONDS);
                    assertThat(reviewed.canSubmit()).isFalse();
                    assertThat(reviewed.reviewedSensorCount()).isEqualTo(6);
                    assertThat(checked(fixture.id())).isFalse();
                    assertThat(decision(saved.judgmentId())).isEqualTo("ACTUAL_ANOMALY");
                }
                case REVIEW_THEN_SUBMIT -> {
                    waiting.get(10, TimeUnit.SECONDS);
                    assertThat(sessionStatus(fixture.id())).isEqualTo("SUBMITTED");
                }
                case REVIEW_THEN_EDIT, SUBMIT_THEN_EDIT, SUBMIT_THEN_REVIEW -> {
                    var expected = order == Sequence.REVIEW_THEN_EDIT
                            ? JudgmentErrorCode.EQUIPMENT_REVIEW_LOCKED : JudgmentErrorCode.SUBMISSION_LOCKED;
                    assertThatThrownBy(() -> waiting.get(10, TimeUnit.SECONDS))
                            .isInstanceOf(ExecutionException.class)
                            .hasCauseInstanceOf(BusinessException.class)
                            .satisfies(error -> assertThat(((BusinessException) error.getCause()).getErrorCode())
                                    .isEqualTo(expected));
                    assertThat(decision(saved.judgmentId())).isEqualTo("NORMAL");
                    assertThat(checked(fixture.id())).isTrue();
                }
            }
        }
    }

    private void awaitSessionLock(long sessionId) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        do {
            Long waits = jdbc.queryForObject("""
                    select count(*)
                    from performance_schema.data_lock_waits waits
                    join performance_schema.data_locks locks
                      on locks.ENGINE_LOCK_ID = waits.REQUESTING_ENGINE_LOCK_ID
                     and locks.ENGINE = waits.ENGINE
                    where locks.OBJECT_SCHEMA = database()
                      and locks.OBJECT_NAME = 'analysis_sessions'
                      and locks.INDEX_NAME = 'PRIMARY'
                      and locks.LOCK_DATA = ?
                    """, Long.class, Long.toString(sessionId));
            if (waits > 0) {
                return;
            }
            try {
                Thread.sleep(25);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                throw new AssertionError(error);
            }
        } while (System.nanoTime() < deadline);
        throw new AssertionError("No MySQL row-lock wait for analysis session " + sessionId);
    }

    private static Object call(Callable<?> command) {
        try {
            return command.call();
        } catch (Exception error) {
            throw new AssertionError(error);
        }
    }

    private Fixture fixture() {
        long id = IDS.addAndGet(100);
        String email = insertUser(id);
        String otherEmail = insertUser(id + 1);
        jdbc.update("insert into analysis_sessions(session_id,user_id,data_date,status) values(?,?,?,'JUDGING')",
                id, id, LocalDate.of(2000, 1, 1).plusDays(id));
        insertResult(id, id, "COMPLETED");
        insertResult(id, id + 20, "EXCLUDED");
        insertSensor(id, id, "TP2", "normal", false);
        var otherSensors = List.of("TP3", "H1", "DV_pressure", "Reservoirs", "Oil_temperature", "Motor_current");
        for (int index = 1; index <= otherSensors.size(); index++) {
            insertSensor(id, id + index, otherSensors.get(index - 1), "unanalyzed", true);
        }
        insertSensor(id + 20, id + 20, "TP2", "normal", false);
        return new Fixture(id, email, otherEmail);
    }

    private String insertUser(long id) {
        String email = "judgment-" + id + "@example.test";
        jdbc.update("insert into users(user_id,email,password,name,role) values(?,?,?,?,'USER')",
                id, email, UUID.randomUUID().toString(), "User " + id);
        return email;
    }

    private void insertResult(long session, long equipment, String status) {
        jdbc.update("insert into equipments(equipment_id,equipment_code,equipment_name) values(?,?,?)",
                equipment, "TEST-" + equipment, "Fixture");
        jdbc.update("""
                insert into uploaded_files
                (file_id,session_id,equipment_id,original_name,file_path,file_size,uploaded_by,validation_status)
                values(?,?,?,'fixture','fixture',1,?,'VALID')
                """, equipment, session, equipment, session);
        jdbc.update("insert into analysis_results(result_id,session_id,equipment_id,file_id,status) values(?,?,?,?,?)",
                equipment, session, equipment, equipment, status);
    }

    private void insertSensor(long result, long sensor, String name, String aiStatus, boolean reviewed) {
        jdbc.update("""
                insert into sensor_results
                (sensor_result_id,result_id,sensor_name,ai_status,reviewed,reviewed_by,reviewed_at)
                values(?,?,?,?,?,?,?)
                """, sensor, result, name, aiStatus, reviewed, reviewed ? result : null,
                reviewed ? LocalDateTime.of(2026, 12, 1, 0, 0) : null);
    }

    private SensorReviewResponse reviewLast(Fixture fixture) {
        return reviews.review(fixture.id(), fixture.id(), "TP2", fixture.email());
    }

    private Object edit(Fixture fixture) {
        return judgments.save(fixture.id(), fixture.id(), "TP2", Judgment.Decision.ACTUAL_ANOMALY, fixture.email());
    }

    private boolean checked(long id) {
        return jdbc.queryForObject("select reviewed from sensor_results where sensor_result_id=?", Boolean.class, id);
    }

    private String sessionStatus(long id) {
        return jdbc.queryForObject("select status from analysis_sessions where session_id=?", String.class, id);
    }

    private String decision(long id) {
        return jdbc.queryForObject("select judgment from judgments where judgment_id=?", String.class, id);
    }

    enum Sequence {
        EDIT_THEN_REVIEW, REVIEW_THEN_EDIT, REVIEW_THEN_SUBMIT, SUBMIT_THEN_EDIT, SUBMIT_THEN_REVIEW
    }

    private record Fixture(long id, String email, String otherEmail) {
    }
}