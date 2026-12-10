package com.plab.backend.inspection;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InspectionRequestEquipmentRepository extends JpaRepository<InspectionRequestEquipment, Long> {

    List<InspectionRequestEquipment> findByRequestIdInOrderByIdAsc(Collection<Long> requestIds);

    boolean existsBySessionIdAndEquipmentIdIn(Long sessionId, Collection<Long> equipmentIds);

    @Query("""
            select link.equipmentId from InspectionRequestEquipment link
            where link.sessionId = :analysisId and link.equipmentId in :equipmentIds
            """)
    Set<Long> findLockedEquipmentIds(@Param("analysisId") long analysisId, @Param("equipmentIds") Set<Long> equipmentIds);
}
