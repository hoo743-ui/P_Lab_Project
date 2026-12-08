package com.plab.backend.inspection;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InspectionRequestRepository extends JpaRepository<InspectionRequest, Long> {

    Page<InspectionRequest> findByStatus(InspectionRequest.Status status, Pageable pageable);

    long countByStatus(InspectionRequest.Status status);
}
