package com.plab.backend.dashboard;

import com.plab.backend.dashboard.dto.DashboardResponses.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.sql.Date;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Repository;

/** Read-only dashboard projection over the current Flyway schema.
 * No dependency on unmerged domain implementations; see dashboard package-info
 * for the intended cross-package service integration after team alignment.
 */
@Repository
public class DashboardRepository {
    private final NamedParameterJdbcTemplate jdbc;
    public DashboardRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Session session(LocalDate date, boolean submittedOnly) {
        String sql = "SELECT session_id, status, submitted_at FROM analysis_sessions WHERE data_date = :date"
                + (submittedOnly ? " AND status = 'SUBMITTED'" : "");
        return jdbc.query(sql, Map.of("date", Date.valueOf(date)), (rs, i) -> new Session(
                rs.getLong("session_id"), rs.getString("status"),
                "SUBMITTED".equals(rs.getString("status")), rs.getObject("submitted_at", LocalDateTime.class)))
                .stream().findFirst().orElse(null);
    }

    public ReviewCounts reviewCounts(long analysisId) {
        return jdbc.queryForObject("""
                SELECT COUNT(sr.sensor_result_id) AS total_sensors,
                       COUNT(CASE WHEN sr.reviewed = TRUE THEN 1 END) AS reviewed_sensors,
                       COUNT(CASE WHEN sr.reviewed = FALSE THEN 1 END) AS pending_reviews,
                       COUNT(CASE WHEN sr.ai_status IN ('NORMAL','ANOMALY')
                                       AND j.judgment_id IS NULL THEN 1 END) AS pending_judgments
                FROM analysis_results a
                JOIN sensor_results sr ON sr.result_id = a.result_id
                LEFT JOIN judgments j ON j.sensor_result_id = sr.sensor_result_id
                WHERE a.session_id = :id
                """, Map.of("id", analysisId), (rs, i) -> new ReviewCounts(
                rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)));
    }

    public InspectionCounts inspectionCounts() {
        return jdbc.queryForObject("""
                SELECT COUNT(CASE WHEN status = 'PENDING_CHECK' THEN 1 END) AS pending_check,
                       COUNT(CASE WHEN status = 'IN_PROGRESS' THEN 1 END) AS in_progress,
                       COUNT(CASE WHEN status = 'COMPLETED' THEN 1 END) AS completed
                FROM inspection_requests
                """, Map.of(), (rs, i) -> new InspectionCounts(rs.getLong(1), rs.getLong(2), rs.getLong(3)));
    }

    public MaintenanceCounts maintenanceCounts(Long analysisId, boolean submittedOnly) {
        String sql = """
                SELECT COUNT(CASE WHEN m.status = 'SUBMITTED' THEN 1 END) AS submitted,
                       COUNT(CASE WHEN m.status = 'CONFIRMED' THEN 1 END) AS confirmed
                FROM maintenance_records m JOIN inspection_items i ON i.item_id = m.item_id
                JOIN inspection_requests r ON r.request_id = i.request_id
                JOIN analysis_sessions s ON s.session_id = r.session_id WHERE 1=1
                """;
        var params = new MapSqlParameterSource();
        if (analysisId != null) { sql += " AND s.session_id = :id"; params.addValue("id", analysisId); }
        if (submittedOnly) sql += " AND s.status = 'SUBMITTED'";
        return jdbc.queryForObject(sql, params, (rs, i) -> new MaintenanceCounts(rs.getLong(1), rs.getLong(2)));
    }

    public List<EquipmentResult> equipments(long analysisId) {
        return jdbc.query("""
                SELECT e.equipment_id, e.equipment_code, e.equipment_name, a.status, a.risk_level, a.health_index
                FROM analysis_results a JOIN equipments e ON e.equipment_id = a.equipment_id
                JOIN analysis_sessions s ON s.session_id = a.session_id
                WHERE s.session_id = :id AND s.status = 'SUBMITTED' ORDER BY e.equipment_id
                """, Map.of("id", analysisId), (rs, i) -> new EquipmentResult(rs.getLong(1), rs.getString(2),
                rs.getString(3), rs.getString(4), rs.getString(5), nullableHealthIndex(rs.getBigDecimal(6))));
    }

    private static Double nullableHealthIndex(java.math.BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }

    public List<EquipmentStatistics> statistics(LocalDate date, Long analysisId) {
        String sql = """
                SELECT e.equipment_id, e.equipment_code, e.equipment_name,
                  COUNT(CASE WHEN sr.ai_status IN ('NORMAL','ANOMALY') AND j.judgment_id IS NULL THEN 1 END) AS pending,
                  COUNT(CASE WHEN sr.ai_status = 'ANOMALY' AND j.judgment = 'ACTUAL_ANOMALY' THEN 1 END) AS tp,
                  COUNT(CASE WHEN sr.ai_status = 'ANOMALY' AND j.judgment = 'NORMAL' THEN 1 END) AS fp,
                  COUNT(CASE WHEN sr.ai_status = 'NORMAL' AND j.judgment = 'ACTUAL_ANOMALY' THEN 1 END) AS fn,
                  COUNT(CASE WHEN sr.ai_status = 'NORMAL' AND j.judgment = 'NORMAL' THEN 1 END) AS tn
                FROM analysis_results a JOIN analysis_sessions s ON s.session_id = a.session_id
                JOIN equipments e ON e.equipment_id = a.equipment_id
                LEFT JOIN sensor_results sr ON sr.result_id = a.result_id
                LEFT JOIN judgments j ON j.sensor_result_id = sr.sensor_result_id
                WHERE s.status = 'SUBMITTED'
                """;
        var params = new MapSqlParameterSource();
        if (date != null) { sql += " AND s.data_date = :date"; params.addValue("date", Date.valueOf(date)); }
        if (analysisId != null) { sql += " AND s.session_id = :id"; params.addValue("id", analysisId); }
        sql += " GROUP BY e.equipment_id, e.equipment_code, e.equipment_name ORDER BY e.equipment_id";
        return jdbc.query(sql, params, (rs, i) -> new EquipmentStatistics(rs.getLong(1), rs.getString(2),
                rs.getString(3), new Counts(rs.getLong(4), rs.getLong(5), rs.getLong(6), rs.getLong(7), rs.getLong(8))));
    }
}
