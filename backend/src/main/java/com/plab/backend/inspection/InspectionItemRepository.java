package com.plab.backend.inspection;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InspectionItemRepository extends JpaRepository<InspectionItem, Long> {

    List<InspectionItem> findByRequestIdInOrderByIdAsc(Collection<Long> requestIds);

    Optional<InspectionItem> findByIdAndRequestId(Long id, Long requestId);

    long countByRequestId(Long requestId);

    long countByRequestIdAndCheckedTrue(Long requestId);
}
