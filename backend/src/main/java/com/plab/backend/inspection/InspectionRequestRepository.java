package com.plab.backend.inspection;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface InspectionRequestRepository extends JpaRepository<InspectionRequest, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<InspectionRequest> findForUpdateById(Long id);
}
