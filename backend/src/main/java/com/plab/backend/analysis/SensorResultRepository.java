
package com.plab.backend.analysis;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SensorResultRepository
    extends JpaRepository<SensorResult, Long> {

    List<SensorResult> findAllByResultIdOrderByIdAsc(
        Long resultId
    );

    Optional<SensorResult> findByResultIdAndSensorName(
        Long resultId,
        String sensorName
    );

    List<SensorResult> findAllByResultIdAndAiStatus(
        Long resultId,
        String aiStatus
    );

    List<SensorResult> findAllByResultIdAndReviewedFalse(
        Long resultId
    );

    long countByResultId(Long resultId);

    long countByResultIdAndReviewedTrue(Long resultId);

    boolean existsByResultIdAndReviewedFalse(Long resultId);

    void deleteAllByResultId(Long resultId);
}
