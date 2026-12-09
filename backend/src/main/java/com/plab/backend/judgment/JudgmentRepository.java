package com.plab.backend.judgment;

import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JudgmentRepository extends JpaRepository<Judgment, Long> {

    Optional<Judgment> findBySensorResultId(Long sensorResultId);

    long countBySensorResultIdIn(Collection<Long> sensorResultIds);
}
