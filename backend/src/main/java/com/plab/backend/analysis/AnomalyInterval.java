
package com.plab.backend.analysis;

import com.plab.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Entity
@Table(name = "anomaly_intervals")
public class AnomalyInterval extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "interval_id")
    private Long id;

    @Column(name = "result_id", nullable = false)
    private Long resultId;

    @Column(
        name = "start_time",
        nullable = false,
        columnDefinition = "DATETIME(3)"
    )
    private LocalDateTime startTime;

    @Column(
        name = "end_time",
        nullable = false,
        columnDefinition = "DATETIME(3)"
    )
    private LocalDateTime endTime;

    @Column(name = "alarm_minutes", nullable = false)
    private double alarmMinutes;

    @Column(name = "max_score")
    private Double maxScore;

    @Column(name = "risk_level", nullable = false, length = 20)
    private String riskLevel;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(
        name = "sensors",
        nullable = false,
        columnDefinition = "JSON"
    )
    private List<Map<String, Object>> sensors;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(
        name = "top_sensors",
        nullable = false,
        columnDefinition = "JSON"
    )
    private List<Map<String, Object>> topSensors;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    protected AnomalyInterval() {
    }

    private AnomalyInterval(
        Long resultId,
        LocalDateTime startTime,
        LocalDateTime endTime,
        double alarmMinutes,
        Double maxScore,
        String riskLevel,
        List<Map<String, Object>> sensors,
        List<Map<String, Object>> topSensors
    ) {
        this.resultId = resultId;
        this.startTime = startTime;
        this.endTime = endTime;
        this.alarmMinutes = alarmMinutes;
        this.maxScore = maxScore;
        this.riskLevel = riskLevel;
        this.sensors = sensors == null ? List.of() : sensors;
        this.topSensors = topSensors == null ? List.of() : topSensors;
    }

    public static AnomalyInterval create(
        Long resultId,
        LocalDateTime startTime,
        LocalDateTime endTime,
        double alarmMinutes,
        Double maxScore,
        String riskLevel,
        List<Map<String, Object>> sensors,
        List<Map<String, Object>> topSensors
    ) {
        return new AnomalyInterval(
            resultId,
            startTime,
            endTime,
            alarmMinutes,
            maxScore,
            riskLevel,
            sensors,
            topSensors
        );
    }

    public void updateDescription(String description) {
        this.description = description;
    }
}
