package com.plab.backend.judgment;

import com.plab.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;

@Getter
@Entity
@Table(name = "judgments")
public class Judgment extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "judgment_id")
    private Long id;

    @Column(name = "sensor_result_id", nullable = false, unique = true, updatable = false)
    private Long sensorResultId;

    @Column(name = "judged_by", nullable = false)
    private Long judgedById;

    @Enumerated(EnumType.STRING)
    @Column(name = "judgment", nullable = false, length = 20)
    private Decision judgment;

    @Column(name = "judged_at", nullable = false)
    private LocalDateTime judgedAt;

    protected Judgment() {
    }

    private Judgment(Long sensorResultId, Long judgedById, Decision judgment, LocalDateTime judgedAt) {
        this.sensorResultId = sensorResultId;
        update(judgedById, judgment, judgedAt);
    }

    public static Judgment create(Long sensorResultId, Long judgedById, Decision judgment, LocalDateTime judgedAt) {
        return new Judgment(sensorResultId, judgedById, judgment, judgedAt);
    }

    public void update(Long judgedById, Decision judgment, LocalDateTime judgedAt) {
        this.judgedById = judgedById;
        this.judgment = judgment;
        this.judgedAt = judgedAt;
    }

    public enum Decision {
        ACTUAL_ANOMALY,
        NORMAL
    }
}
