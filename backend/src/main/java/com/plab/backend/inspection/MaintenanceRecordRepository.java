package com.plab.backend.inspection;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecord, Long> {

    List<MaintenanceRecord> findByItemIdInOrderByIdAsc(Collection<Long> itemIds);

    boolean existsByItemId(Long itemId);
}
