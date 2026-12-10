package com.plab.backend.inspection;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InspectionItemRepository extends JpaRepository<InspectionItem, Long> {

    List<InspectionItem> findByRequestIdInOrderByIdAsc(Collection<Long> requestIds);

    @Query("select item.requestId from InspectionItem item where item.id = :itemId")
    Optional<Long> findRequestIdById(@Param("itemId") Long itemId);

    Optional<InspectionItem> findByIdAndRequestId(Long id, Long requestId);

    long countByRequestId(Long requestId);

    long countByRequestIdAndCheckedTrue(Long requestId);

    @Query("""
            select item.judgmentId from InspectionItem item
            join InspectionRequest request on request.id = item.requestId
            where request.sessionId = :analysisId and item.judgmentId in :judgmentIds
            """)
    Set<Long> findRequestedJudgmentIds(@Param("analysisId") long analysisId,
                                       @Param("judgmentIds") Set<Long> judgmentIds);
}
