package com.plab.backend.inspection;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InspectionItemRepository extends JpaRepository<InspectionItem, Long> {

    List<InspectionItem> findByRequestIdInOrderByIdAsc(Collection<Long> requestIds);
}
