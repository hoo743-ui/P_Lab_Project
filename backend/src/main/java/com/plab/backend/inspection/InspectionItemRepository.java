package com.plab.backend.inspection;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InspectionItemRepository extends JpaRepository<InspectionItem, Long> {

    @Query("select item.requestId from InspectionItem item where item.id = :itemId")
    Optional<Long> findRequestIdById(@Param("itemId") Long itemId);

    Optional<InspectionItem> findByIdAndRequestId(Long id, Long requestId);
}
