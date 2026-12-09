package com.plab.backend.inspection;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecord, Long> {

    @Query("""
            select record from MaintenanceRecord record
            join InspectionItem item on item.id = record.itemId
            join InspectionRequestEquipment link on link.id = item.requestEquipmentId
            where (:status is null or record.status = :status)
              and (:requestId is null or item.requestId = :requestId)
              and (:equipmentId is null or link.equipmentId = :equipmentId)
            """)
    Page<MaintenanceRecord> findForList(@Param("status") MaintenanceRecord.Status status,
                                       @Param("requestId") Long requestId, @Param("equipmentId") Long equipmentId,
                                       Pageable pageable);
}
