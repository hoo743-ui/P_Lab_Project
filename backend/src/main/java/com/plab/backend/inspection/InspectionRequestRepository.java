package com.plab.backend.inspection;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface InspectionRequestRepository extends JpaRepository<InspectionRequest, Long> {

    Page<InspectionRequest> findByStatus(InspectionRequest.Status status, Pageable pageable);

    long countByStatus(InspectionRequest.Status status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<InspectionRequest> findForUpdateById(Long id);
}
