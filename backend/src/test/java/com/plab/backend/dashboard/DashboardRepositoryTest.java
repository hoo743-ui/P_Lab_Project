package com.plab.backend.dashboard;

import com.plab.backend.dashboard.dto.DashboardResponses.*;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.junit.jupiter.api.Assertions.*;

/** Isolated H2 fixture for dashboard SQL. Does not touch the local MySQL database.
 * Only the columns used by the projection are declared; full MySQL migrations
 * are validated separately by the repository's existing MigrationMySqlTest.
 */
class DashboardRepositoryTest {
    private JdbcTemplate jdbc;
    private DashboardService service;
    private static final LocalDate DRAFT = LocalDate.of(2026, 12, 8);
    private static final LocalDate SENT = LocalDate.of(2026, 12, 7);

    @BeforeEach
    void setUp() {
        var dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:dashboard_" + UUID.randomUUID().toString().replace("-", "")
                        + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        dataSource.setDriverClassName("org.h2.Driver");
        jdbc = new JdbcTemplate(dataSource);
        service = new DashboardService(new DashboardRepository(new NamedParameterJdbcTemplate(dataSource)));
        // Names and types follow the current Flyway migration; non-projected columns omitted.
        jdbc.execute("CREATE TABLE analysis_sessions (session_id BIGINT PRIMARY KEY, data_date DATE UNIQUE, status VARCHAR(20), submitted_at TIMESTAMP)");
        jdbc.execute("CREATE TABLE equipments (equipment_id BIGINT PRIMARY KEY, equipment_code VARCHAR(50), equipment_name VARCHAR(100))");
        jdbc.execute("CREATE TABLE analysis_results (result_id BIGINT PRIMARY KEY, session_id BIGINT, equipment_id BIGINT, status VARCHAR(30), risk_level VARCHAR(20), health_index DECIMAL(5,2))");
        jdbc.execute("CREATE TABLE sensor_results (sensor_result_id BIGINT PRIMARY KEY, result_id BIGINT, ai_status VARCHAR(20), reviewed BOOLEAN NOT NULL)");
        jdbc.execute("CREATE TABLE judgments (judgment_id BIGINT PRIMARY KEY, sensor_result_id BIGINT UNIQUE, judgment VARCHAR(20))");
        jdbc.execute("CREATE TABLE inspection_requests (request_id BIGINT PRIMARY KEY, session_id BIGINT, status VARCHAR(20))");
        jdbc.execute("CREATE TABLE inspection_items (item_id BIGINT PRIMARY KEY, request_id BIGINT)");
        jdbc.execute("CREATE TABLE maintenance_records (record_id BIGINT PRIMARY KEY, item_id BIGINT, status VARCHAR(20))");

        jdbc.update("INSERT INTO analysis_sessions VALUES (10, DATE '2026-12-08', 'JUDGING', NULL), (20, DATE '2026-12-07', 'SUBMITTED', TIMESTAMP '2026-12-07 12:00:00'), (30, DATE '2026-12-06', 'SUBMITTED', TIMESTAMP '2026-12-06 12:00:00')");
        jdbc.update("INSERT INTO equipments VALUES (1, 'APU-1', 'APU 1'), (2, 'APU-2', 'APU 2')");
        jdbc.update("INSERT INTO analysis_results VALUES (101, 10, 1, 'COMPLETED', 'WARNING', 80), (201, 20, 1, 'COMPLETED', 'DANGER', 67.50), (202, 20, 2, 'COMPLETED', 'UNANALYZED', NULL), (301, 30, 1, 'COMPLETED', 'NORMAL', 100)");
        jdbc.update("INSERT INTO sensor_results VALUES (1, 101, 'NORMAL', TRUE), (2, 101, 'UNANALYZED', TRUE), (3, 101, 'ANOMALY', FALSE), (4, 201, 'ANOMALY', TRUE), (5, 201, 'ANOMALY', TRUE), (6, 201, 'NORMAL', TRUE), (7, 201, 'NORMAL', TRUE), (8, 202, 'UNANALYZED', TRUE), (9, 201, 'NORMAL', FALSE), (10, 301, 'NORMAL', TRUE)");
        jdbc.update("INSERT INTO judgments VALUES (1, 1, 'NORMAL'), (4, 4, 'ACTUAL_ANOMALY'), (5, 5, 'NORMAL'), (6, 6, 'ACTUAL_ANOMALY'), (7, 7, 'NORMAL'), (10, 10, 'NORMAL')");
        jdbc.update("INSERT INTO inspection_requests VALUES (1, 20, 'PENDING_CHECK'), (2, 20, 'IN_PROGRESS'), (3, 30, 'COMPLETED')");
        jdbc.update("INSERT INTO inspection_items VALUES (1, 1), (2, 2), (3, 3)");
        jdbc.update("INSERT INTO maintenance_records VALUES (1, 2, 'SUBMITTED'), (2, 2, 'CONFIRMED'), (3, 3, 'CONFIRMED')");
    }

    @Test
    void fieldUsesDateForAnalysisButSharedRequestsAcrossDates() {
        var field = service.field(DRAFT);
        assertEquals(10L, field.analysis().analysisId().longValue());
        assertFalse(field.analysis().submitted());
        assertEquals(new InspectionCounts(1, 1, 1), field.inspection());
        assertEquals(new MaintenanceCounts(1, 2), field.maintenance());
        assertEquals(new ReviewCounts(3, 2, 1, 1), field.review());
        var emptyDate = service.field(LocalDate.of(2026, 12, 1));
        assertNull(emptyDate.analysis());
        assertEquals(ReviewCounts.empty(), emptyDate.review());
        assertEquals(field.inspection(), emptyDate.inspection());
        assertEquals(field.maintenance(), emptyDate.maintenance());
    }

    @Test
    void reviewResetIsReflectedWithoutChangingJudgmentCount() {
        // Simulate the atomic change made by the judgment/analysis domain, not dashboard.
        jdbc.update("UPDATE judgments SET judgment='ACTUAL_ANOMALY' WHERE judgment_id=1");
        jdbc.update("UPDATE sensor_results SET reviewed=FALSE WHERE sensor_result_id=1");
        assertEquals(new ReviewCounts(3, 1, 2, 1), service.field(DRAFT).review());
    }

    @Test
    void adminSeesOnlySubmittedAnalysisForSelectedDate() {
        var draft = service.admin(DRAFT);
        assertNull(draft.analysis());
        assertTrue(draft.equipments().isEmpty());
        assertEquals(new MaintenanceCounts(0, 0), draft.maintenance());
        var sent = service.admin(SENT);
        assertTrue(sent.analysis().submitted());
        assertNotNull(sent.analysis().submittedAt());
        assertEquals(2, sent.equipments().size());
        assertEquals(Double.valueOf(67.5), sent.equipments().get(0).healthIndex());
        assertNull(sent.equipments().get(1).healthIndex());
        assertEquals(new MaintenanceCounts(1, 1), sent.maintenance());
    }

    @Test
    void statisticsUseFinalJudgmentExcludeUnanalyzedAndFilterByDateAndId() {
        var stats = service.statistics(SENT, 20L);
        assertEquals(new Counts(1, 1, 1, 1, 1), stats.total());
        assertEquals(2, stats.equipments().size());
        assertEquals(new Counts(0, 0, 0, 0, 0), stats.equipments().get(1).counts());
        assertEquals(new Counts(0, 0, 0, 0, 0), service.statistics(DRAFT, 10L).total());
        assertEquals(new Counts(0, 0, 0, 0, 0), service.statistics(SENT, 30L).total());
        assertEquals(new Counts(1, 1, 1, 1, 2), service.statistics(null, null).total());
        jdbc.update("UPDATE judgments SET judgment='NORMAL' WHERE judgment_id=4");
        assertEquals(new Counts(1, 0, 2, 1, 1), service.statistics(SENT, 20L).total());
    }
}
