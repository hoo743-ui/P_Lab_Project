
package com.plab.backend.analysis;

import com.plab.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.Getter;

@Getter
@Entity
@Table(
    name = "anomaly_scores",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_scores_result_time",
            columnNames = {"result_id", "scored_at"}
        )
    }
)
public class AnomalyScore extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "score_id")
    private Long id;

    @Column(name = "result_id", nullable = false)
    private Long resultId;

    @Column(
        name = "scored_at",
        nullable = false,
        columnDefinition = "DATETIME(3)"
    )
    private LocalDateTime scoredAt;

    @Column(name = "anomaly_score")
    private Double anomalyScore;

    protected AnomalyScore() {
    }

    private AnomalyScore(
        Long resultId,
        LocalDateTime scoredAt,
        Double anomalyScore
    ) {
        this.resultId = resultId;
        this.scoredAt = scoredAt;
        this.anomalyScore = anomalyScore;
    }

    public static AnomalyScore create(
        Long resultId,
        LocalDateTime scoredAt,
        Double anomalyScore
    ) {
        return new AnomalyScore(
            resultId,
            scoredAt,
            anomalyScore
        );
    }
}
