
package com.plab.backend.analysis;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnomalyIntervalRepository
    extends JpaRepository<AnomalyInterval, Long> {

    List<AnomalyInterval> findAllByResultIdOrderByStartTimeAsc(
        Long resultId
    );

    List<AnomalyInterval> findAllByResultIdAndRiskLevelOrderByStartTimeAsc(
        Long resultId,
        String riskLevel
    );

    long countByResultId(Long resultId);

    boolean existsByResultId(Long resultId);

    void deleteAllByResultId(Long resultId);
}
