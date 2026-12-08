package com.plab.backend.inspection;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InspectionRequestEquipmentRepository extends JpaRepository<InspectionRequestEquipment, Long> {

    List<InspectionRequestEquipment> findByRequestIdInOrderByIdAsc(Collection<Long> requestIds);

    boolean existsBySessionIdAndEquipmentIdIn(Long sessionId, Collection<Long> equipmentIds);
}
