
package com.plab.backend.analysis;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnomalyScoreRepository
    extends JpaRepository<AnomalyScore, Long> {

    List<AnomalyScore> findAllByResultIdOrderByScoredAtAsc(
        Long resultId
    );

    List<AnomalyScore>
    findAllByResultIdAndScoredAtBetweenOrderByScoredAtAsc(
        Long resultId,
        LocalDateTime startTime,
        LocalDateTime endTime
    );

    long countByResultId(Long resultId);

    boolean existsByResultId(Long resultId);

    void deleteAllByResultId(Long resultId);
}
