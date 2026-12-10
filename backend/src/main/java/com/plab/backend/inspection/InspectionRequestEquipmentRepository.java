package com.plab.backend.inspection;

import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InspectionRequestEquipmentRepository extends JpaRepository<InspectionRequestEquipment, Long> {
    @Query("""
            select link.equipmentId from InspectionRequestEquipment link
            where link.sessionId = :analysisId and link.equipmentId in :equipmentIds
            """)
    Set<Long> findLockedEquipmentIds(@Param("analysisId") long analysisId, @Param("equipmentIds") Set<Long> equipmentIds);
}
